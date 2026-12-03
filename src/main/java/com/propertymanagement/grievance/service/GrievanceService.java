package com.propertymanagement.grievance.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.service.NumberSequenceService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.grievance.domain.Grievance;
import com.propertymanagement.grievance.domain.GrievanceCategory;
import com.propertymanagement.grievance.domain.GrievanceStatus;
import com.propertymanagement.grievance.repository.GrievanceRepository;
import com.propertymanagement.grievance.web.dto.GrievanceDtos;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.lease.repository.PersonRepository;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DPDP grievance redressal. Any signed-in data principal can raise a grievance; staff with the
 * property in scope triage and resolve it. SLA: 30 days for privacy requests, 7 days otherwise.
 */
@Service
public class GrievanceService {

	private final GrievanceRepository repository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final NumberSequenceService numberSequenceService;
	private final NotificationService notificationService;
	private final AuditService auditService;
	private final PersonRepository personRepository;
	private final LeasePartyRepository partyRepository;
	private final LeaseRepository leaseRepository;

	public GrievanceService(GrievanceRepository repository, PropertyService propertyService,
			AccessService accessService, NumberSequenceService numberSequenceService,
			NotificationService notificationService, AuditService auditService,
			PersonRepository personRepository, LeasePartyRepository partyRepository,
			LeaseRepository leaseRepository) {
		this.repository = repository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.numberSequenceService = numberSequenceService;
		this.notificationService = notificationService;
		this.auditService = auditService;
		this.personRepository = personRepository;
		this.partyRepository = partyRepository;
		this.leaseRepository = leaseRepository;
	}

	@Transactional
	public Grievance create(GrievanceDtos.CreateRequest request, UserPrincipal principal) {
		UUID propertyId = resolveProperty(request.propertyId(), principal);
		if (propertyId != null) {
			propertyService.require(propertyId);
			if (accessService.canSeeProperty(principal, propertyId)) {
				accessService.requireProperty(principal, propertyId);
			}
		}
		Grievance grievance = new Grievance();
		grievance.setReference(numberSequenceService.next("GRV", LocalDate.now()));
		grievance.setPropertyId(propertyId);
		grievance.setRaisedByUserId(principal.id());
		grievance.setCategory(request.category());
		grievance.setSubject(request.subject().trim());
		grievance.setDescription(request.description().trim());
		grievance.setStatus(GrievanceStatus.OPEN);
		grievance.setDueOn(LocalDate.now().plusDays(request.category() == GrievanceCategory.PRIVACY ? 30 : 7));
		repository.save(grievance);
		auditService.record("grievance.created", "Grievance", grievance.getId(), null, snapshot(grievance));
		return grievance;
	}

	@Transactional(readOnly = true)
	public Page<Grievance> mine(UserPrincipal principal, Pageable pageable) {
		return repository.findAllByRaisedByUserIdOrderByCreatedAtDesc(principal.id(), pageable);
	}

	@Transactional(readOnly = true)
	public Grievance myDetail(UUID id, UserPrincipal principal) {
		return repository.findByIdAndRaisedByUserId(id, principal.id())
				.orElseThrow(() -> ApiException.notFound("GRIEVANCE_NOT_FOUND", "Grievance not found"));
	}

	@Transactional(readOnly = true)
	public Page<Grievance> list(UUID propertyId, GrievanceStatus status, UserPrincipal principal,
			Pageable pageable) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		if (status == null) {
			return repository.findAllByPropertyIdOrderByCreatedAtDesc(propertyId, pageable);
		}
		return repository.findAllByPropertyIdAndStatusInOrderByCreatedAtDesc(propertyId, List.of(status),
				pageable);
	}

	@Transactional(readOnly = true)
	public Grievance detail(UUID propertyId, UUID id, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return repository.findByIdAndPropertyId(id, propertyId)
				.orElseThrow(() -> ApiException.notFound("GRIEVANCE_NOT_FOUND", "Grievance not found"));
	}

	@Transactional
	public Grievance update(UUID propertyId, UUID id, GrievanceDtos.UpdateRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Grievance grievance = repository.findByIdAndPropertyId(id, propertyId)
				.orElseThrow(() -> ApiException.notFound("GRIEVANCE_NOT_FOUND", "Grievance not found"));
		if (!grievance.getStatus().canMoveTo(request.status())) {
			throw ApiException.conflict("INVALID_GRIEVANCE_STATE",
					"Cannot move a grievance from " + grievance.getStatus() + " to " + request.status());
		}
		Map<String, Object> before = snapshot(grievance);
		grievance.setStatus(request.status());
		if (request.assignedToUserId() != null) {
			grievance.setAssignedToUserId(request.assignedToUserId());
		}
		if (request.resolutionNote() != null) {
			grievance.setResolutionNote(request.resolutionNote());
		}
		if (request.status() == GrievanceStatus.RESOLVED && grievance.getResolvedAt() == null) {
			grievance.setResolvedAt(Instant.now());
		}
		repository.save(grievance);
		auditService.record("grievance.updated", "Grievance", grievance.getId(), before, snapshot(grievance));
		notifyRaisedBy(grievance);
		return grievance;
	}

	@Transactional(readOnly = true)
	public List<Grievance> overdue(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate on = asOf == null ? LocalDate.now() : asOf;
		return repository.findAllByPropertyIdAndStatusInAndDueOnBeforeOrderByDueOnAsc(propertyId,
				List.of(GrievanceStatus.OPEN, GrievanceStatus.IN_PROGRESS), on);
	}

	private void notifyRaisedBy(Grievance grievance) {
		notificationService.notify(NotificationEvent.GRIEVANCE_UPDATED,
				notificationService.user(grievance.getRaisedByUserId()),
				Map.of("reference", grievance.getReference(),
						"status", grievance.getStatus().name(),
						"note", grievance.getResolutionNote() == null ? "" : grievance.getResolutionNote()),
				"Grievance", grievance.getId(),
				NotificationEvent.GRIEVANCE_UPDATED.name() + ":" + grievance.getId() + ":"
						+ grievance.getStatus());
	}

	private UUID resolveProperty(UUID requested, UserPrincipal principal) {
		if (requested != null) {
			return requested;
		}
		if (principal.isAdmin() || !principal.propertyIds().isEmpty()) {
			return null;
		}
		Person person = personRepository.findByUserId(principal.id()).orElse(null);
		if (person == null) {
			return null;
		}
		for (LeaseParty party : partyRepository.findAllByPersonId(person.getId())) {
			Lease lease = leaseRepository.findById(party.getLeaseId()).orElse(null);
			if (lease != null) {
				return lease.getPropertyId();
			}
		}
		return null;
	}

	private Map<String, Object> snapshot(Grievance grievance) {
		return AuditService.snapshot(
				"reference", grievance.getReference(),
				"propertyId", grievance.getPropertyId() == null ? null : grievance.getPropertyId().toString(),
				"category", grievance.getCategory() == null ? null : grievance.getCategory().name(),
				"status", grievance.getStatus() == null ? null : grievance.getStatus().name(),
				"assignedToUserId", grievance.getAssignedToUserId() == null ? null
						: grievance.getAssignedToUserId().toString(),
				"dueOn", grievance.getDueOn() == null ? null : grievance.getDueOn().toString());
	}
}
