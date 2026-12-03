package com.propertymanagement.screening.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.consent.domain.ConsentPurpose;
import com.propertymanagement.consent.domain.ConsentRecord;
import com.propertymanagement.consent.repository.ConsentRecordRepository;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.PartyRole;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.lease.repository.PersonRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.screening.domain.ScreeningReport;
import com.propertymanagement.screening.domain.ScreeningStatus;
import com.propertymanagement.screening.repository.ScreeningReportRepository;
import com.propertymanagement.screening.web.dto.ScreeningDtos;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tenant screening is gated on an active CREDIT_CHECK consent from the data principal, as required
 * by the DPDP Act. Without consent the request is refused rather than silently screened.
 */
@Service
public class TenantScreeningService {

	private final TenantScreeningProvider provider;
	private final ScreeningReportRepository repository;
	private final LeaseRepository leaseRepository;
	private final LeasePartyRepository partyRepository;
	private final PersonRepository personRepository;
	private final ConsentRecordRepository consentRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public TenantScreeningService(TenantScreeningProvider provider, ScreeningReportRepository repository,
			LeaseRepository leaseRepository, LeasePartyRepository partyRepository,
			PersonRepository personRepository, ConsentRecordRepository consentRepository,
			PropertyService propertyService, AccessService accessService, AuditService auditService) {
		this.provider = provider;
		this.repository = repository;
		this.leaseRepository = leaseRepository;
		this.partyRepository = partyRepository;
		this.personRepository = personRepository;
		this.consentRepository = consentRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional
	public ScreeningDtos.ReportResponse screen(UUID propertyId, UUID leaseId,
			ScreeningDtos.ScreenRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		leaseRepository.findByIdAndPropertyId(leaseId, propertyId)
				.orElseThrow(() -> ApiException.notFound("LEASE_NOT_FOUND", "Lease not found"));

		Person person = resolvePerson(leaseId, request == null ? null : request.personId());
		if (person.getUserId() == null) {
			throw ApiException.conflict("SCREENING_CONSENT_REQUIRED",
					"The tenant has no portal account, so consent cannot be recorded");
		}
		ConsentRecord consent = resolveConsent(person.getUserId(),
				request == null ? null : request.consentRecordId());
		if (consent == null) {
			throw ApiException.conflict("SCREENING_CONSENT_REQUIRED",
					"Record an active CREDIT_CHECK consent before screening this tenant");
		}

		var result = provider.screen(new TenantScreeningProvider.Request(leaseId, person.getFullName(),
				person.getEmail(), person.getPhone(), person.getPanEnc()));
		ScreeningReport report = new ScreeningReport();
		report.setLeaseId(leaseId);
		report.setPersonId(person.getId());
		report.setProvider(provider.name());
		report.setStatus("COMPLETED".equalsIgnoreCase(result.status())
				? ScreeningStatus.COMPLETED : ScreeningStatus.FAILED);
		report.setScore(result.score());
		report.setRecommendation(result.recommendation());
		report.setSummary(result.summary());
		report.setConsentRecordId(consent.getId());
		repository.save(report);
		auditService.record("screening.completed", "ScreeningReport", report.getId(), null,
				Map.of("leaseId", leaseId.toString(), "personId", person.getId().toString(),
						"recommendation", result.recommendation() == null ? "" : result.recommendation(),
						"score", result.score() == null ? "" : result.score()));
		return ScreeningDtos.ReportResponse.from(report);
	}

	@Transactional(readOnly = true)
	public List<ScreeningDtos.ReportResponse> list(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		leaseRepository.findByIdAndPropertyId(leaseId, propertyId)
				.orElseThrow(() -> ApiException.notFound("LEASE_NOT_FOUND", "Lease not found"));
		return repository.findAllByLeaseIdOrderByCreatedAtDesc(leaseId).stream()
				.map(ScreeningDtos.ReportResponse::from)
				.toList();
	}

	private Person resolvePerson(UUID leaseId, UUID personId) {
		List<LeaseParty> parties = partyRepository.findAllByLeaseIdAndPartyRoleIn(leaseId,
				List.of(PartyRole.PRIMARY_TENANT, PartyRole.CO_TENANT));
		if (personId != null) {
			return parties.stream()
					.filter(party -> personId.equals(party.getPersonId()))
					.findFirst()
					.flatMap(party -> personRepository.findById(party.getPersonId()))
					.orElseThrow(() -> ApiException.notFound("PERSON_NOT_FOUND",
							"Tenant not found on this lease"));
		}
		return parties.stream()
				.map(party -> personRepository.findById(party.getPersonId()).orElse(null))
				.filter(java.util.Objects::nonNull)
				.findFirst()
				.orElseThrow(() -> ApiException.conflict("TENANT_REQUIRED",
						"Add a tenant to the lease before screening"));
	}

	private ConsentRecord resolveConsent(UUID userId, UUID consentRecordId) {
		if (consentRecordId != null) {
			return consentRepository.findByIdAndUserId(consentRecordId, userId)
					.filter(ConsentRecord::isActive)
					.filter(record -> record.getPurpose() == ConsentPurpose.CREDIT_CHECK)
					.orElse(null);
		}
		return consentRepository.findFirstByUserIdAndPurposeAndWithdrawnAtIsNull(userId,
				ConsentPurpose.CREDIT_CHECK).orElse(null);
	}
}
