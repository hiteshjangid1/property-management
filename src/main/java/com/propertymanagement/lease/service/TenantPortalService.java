package com.propertymanagement.lease.service;

import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.domain.Notice;
import com.propertymanagement.lease.domain.NoticeKind;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.lease.repository.NoticeRepository;
import com.propertymanagement.lease.repository.PersonRepository;
import com.propertymanagement.lease.web.dto.LeaseDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tenant self-service. Access is derived from an active lease party record with
 * {@code portal_access = true}; tenant accounts need no staff role or property scope.
 */
@Service
public class TenantPortalService {

	private static final Set<LeaseStatus> VISIBLE = EnumSet.of(
			LeaseStatus.ACTIVE, LeaseStatus.RENEWAL_OFFERED, LeaseStatus.MONTH_TO_MONTH,
			LeaseStatus.NOTICE_GIVEN, LeaseStatus.ENDED, LeaseStatus.TERMINATED);

	private final PersonRepository personRepository;
	private final LeasePartyRepository partyRepository;
	private final LeaseRepository leaseRepository;
	private final NoticeRepository noticeRepository;
	private final LeaseService leaseService;

	public TenantPortalService(PersonRepository personRepository, LeasePartyRepository partyRepository,
			LeaseRepository leaseRepository, NoticeRepository noticeRepository,
			LeaseService leaseService) {
		this.personRepository = personRepository;
		this.partyRepository = partyRepository;
		this.leaseRepository = leaseRepository;
		this.noticeRepository = noticeRepository;
		this.leaseService = leaseService;
	}

	@Transactional(readOnly = true)
	public List<LeaseDtos.TenantLeaseResponse> listLeases(UserPrincipal principal) {
		Person person = requirePerson(principal.id());
		List<UUID> leaseIds = partyRepository.findAllByPersonId(person.getId()).stream()
				.filter(LeaseParty::isPortalAccess)
				.map(LeaseParty::getLeaseId)
				.distinct()
				.toList();
		if (leaseIds.isEmpty()) {
			return List.of();
		}
		Map<UUID, Lease> leases = new LinkedHashMap<>();
		for (Lease lease : leaseRepository.findAllById(leaseIds)) {
			if (VISIBLE.contains(lease.getStatus())) {
				leases.put(lease.getId(), lease);
			}
		}
		return leases.values().stream()
				.sorted((a, b) -> b.getStartOn().compareTo(a.getStartOn()))
				.map(lease -> {
					LeaseDtos.LeaseDetailResponse detail = leaseService.detail(lease);
					return new LeaseDtos.TenantLeaseResponse(detail.lease(), detail.parties(),
							detail.deposit());
				})
				.toList();
	}

	@Transactional(readOnly = true)
	public LeaseDtos.LeaseDetailResponse getLease(UUID leaseId, UserPrincipal principal) {
		return leaseService.detail(requireLease(principal.id(), leaseId));
	}

	@Transactional(readOnly = true)
	public Lease requireLease(UUID userId, UUID leaseId) {
		Person person = requirePerson(userId);
		boolean portalAccess = partyRepository.findAllByPersonId(person.getId()).stream()
				.anyMatch(party -> party.getLeaseId().equals(leaseId) && party.isPortalAccess());
		if (!portalAccess) {
			throw ApiException.notFound("LEASE_NOT_FOUND", "Lease not found");
		}
		return leaseRepository.findById(leaseId)
				.filter(lease -> VISIBLE.contains(lease.getStatus()))
				.orElseThrow(() -> ApiException.notFound("LEASE_NOT_FOUND", "Lease not found"));
	}

	@Transactional(readOnly = true)
	public List<Notice> listNotices(UUID leaseId, UserPrincipal principal) {
		requireLease(principal.id(), leaseId);
		return noticeRepository.findAllByLeaseIdOrderByCreatedAtDesc(leaseId);
	}

	@Transactional
	public Notice raiseNotice(UUID leaseId, LeaseDtos.NoticeRequest request, UserPrincipal principal) {
		Lease lease = requireLease(principal.id(), leaseId);
		LeaseDtos.NoticeRequest tenantNotice = new LeaseDtos.NoticeRequest(
				NoticeKind.TENANT_NOTICE, request.effectiveOn(), request.reason(), null);
		return leaseService.raiseNoticeForTenant(lease, tenantNotice, principal);
	}

	@Transactional
	public Notice withdrawNotice(UUID leaseId, UUID noticeId, UserPrincipal principal) {
		Lease lease = requireLease(principal.id(), leaseId);
		return leaseService.withdrawNoticeForTenant(lease, noticeId, principal);
	}

	private Person requirePerson(UUID userId) {
		return personRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("LEASE_NOT_FOUND", "Lease not found"));
	}
}
