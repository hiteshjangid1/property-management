package com.propertymanagement.lease.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.lease.domain.AmendmentKind;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseAmendment;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.domain.LeaseTerms;
import com.propertymanagement.lease.domain.Notice;
import com.propertymanagement.lease.domain.NoticeStatus;
import com.propertymanagement.lease.domain.RenewalOffer;
import com.propertymanagement.lease.domain.RenewalStatus;
import com.propertymanagement.lease.repository.LeaseAmendmentRepository;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.lease.repository.NoticeRepository;
import com.propertymanagement.lease.repository.RenewalOfferRepository;
import com.propertymanagement.lease.web.dto.LifecycleDtos;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Lease state changes after creation: signature, amendments, renewal, month-to-month and move-out.
 * Each transition follows the lease state machine in the domain model and is audited.
 */
@Service
public class LeaseLifecycleService {

	private static final Set<LeaseStatus> AMENDABLE = EnumSet.of(LeaseStatus.ACTIVE, LeaseStatus.RENEWAL_OFFERED,
			LeaseStatus.MONTH_TO_MONTH, LeaseStatus.NOTICE_GIVEN);

	private final LeaseService leaseService;
	private final LeaseRepository leaseRepository;
	private final LeaseAmendmentRepository amendmentRepository;
	private final RenewalOfferRepository renewalRepository;
	private final LeasePartyRepository partyRepository;
	private final NoticeRepository noticeRepository;
	private final UnitRepository unitRepository;
	private final AccessService accessService;
	private final AuditService auditService;
	private final NotificationService notificationService;
	private final ObjectMapper objectMapper;

	public LeaseLifecycleService(LeaseService leaseService, LeaseRepository leaseRepository,
			LeaseAmendmentRepository amendmentRepository, RenewalOfferRepository renewalRepository,
			LeasePartyRepository partyRepository, NoticeRepository noticeRepository, UnitRepository unitRepository,
			AccessService accessService, AuditService auditService, NotificationService notificationService,
			ObjectMapper objectMapper) {
		this.leaseService = leaseService;
		this.leaseRepository = leaseRepository;
		this.amendmentRepository = amendmentRepository;
		this.renewalRepository = renewalRepository;
		this.partyRepository = partyRepository;
		this.noticeRepository = noticeRepository;
		this.unitRepository = unitRepository;
		this.accessService = accessService;
		this.auditService = auditService;
		this.notificationService = notificationService;
		this.objectMapper = objectMapper;
	}

	// ---- Signature -----------------------------------------------------

	@Transactional
	public Lease sendForSignature(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		requireStatus(lease, EnumSet.of(LeaseStatus.DRAFT), "Only a draft lease can be sent for signature");
		leaseService.requirePrimaryTenant(leaseId);
		return transition(lease, LeaseStatus.PENDING_SIGNATURE, "lease.sent_for_signature",
				() -> lease.setSentForSignatureAt(Instant.now()));
	}

	@Transactional
	public Lease revertToDraft(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		requireStatus(lease, EnumSet.of(LeaseStatus.PENDING_SIGNATURE), "Only a lease awaiting signature can be voided");
		return transition(lease, LeaseStatus.DRAFT, "lease.signature_voided", () -> lease.setSentForSignatureAt(null));
	}

	// ---- Amendments ----------------------------------------------------

	@Transactional(readOnly = true)
	public List<LeaseAmendment> amendments(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		leaseService.get(propertyId, leaseId, principal);
		return amendmentRepository.findAllByLeaseIdOrderByEffectiveOnAscCreatedAtAsc(leaseId);
	}

	@Transactional(readOnly = true)
	public LifecycleDtos.TermsResponse termsOn(UUID propertyId, UUID leaseId, LocalDate on, UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		LocalDate date = on == null ? LocalDate.now() : on;
		List<LeaseAmendment> history = amendmentRepository.findAllByLeaseIdOrderByEffectiveOnAscCreatedAtAsc(leaseId);
		return new LifecycleDtos.TermsResponse(date, LeaseTerms.rentOn(lease, history, date),
				LeaseTerms.maintenanceOn(lease, history, date), lease.getEndOn(), lease.getDueDay(),
				lease.getNoticeDays());
	}

	@Transactional
	public LeaseAmendment amend(UUID propertyId, UUID leaseId, LifecycleDtos.AmendmentRequest request,
			UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		requireStatus(lease, AMENDABLE, "Only a signed, running lease can be amended; edit drafts directly");
		boolean moneyChange = request.rentAmount() != null || request.maintenanceCharge() != null;
		if (!moneyChange && request.endOn() == null && request.dueDay() == null && request.noticeDays() == null) {
			throw ApiException.badRequest("AMENDMENT_EMPTY", "Change at least one term");
		}
		LocalDate effectiveOn = request.effectiveOn();
		if (effectiveOn.isBefore(lease.getStartOn())) {
			throw ApiException.badRequest("INVALID_EFFECTIVE_DATE", "An amendment cannot take effect before the lease starts");
		}
		if (moneyChange && effectiveOn.getDayOfMonth() != 1) {
			throw ApiException.badRequest("MONEY_CHANGE_MID_MONTH",
					"Rent and maintenance changes take effect from the first day of a month");
		}
		if (request.endOn() != null) {
			if (!request.endOn().isAfter(lease.getStartOn())) {
				throw ApiException.badRequest("INVALID_LEASE_DATES", "The end date must be after the start date");
			}
			boolean clash = leaseRepository.findAllByUnitIdAndStatusIn(lease.getUnitId(), LeaseService.OCCUPYING).stream()
					.filter(other -> !other.getId().equals(lease.getId()))
					.anyMatch(other -> !other.getStartOn().isAfter(request.endOn())
							&& !other.billingEnd().isBefore(lease.getStartOn()));
			if (clash) {
				throw ApiException.conflict("UNIT_ALREADY_LEASED", "Another lease on the unit overlaps the new end date");
			}
		}

		List<LeaseAmendment> history = amendmentRepository.findAllByLeaseIdOrderByEffectiveOnAscCreatedAtAsc(leaseId);
		Map<String, Object> changes = new LinkedHashMap<>();
		if (request.rentAmount() != null) {
			changes.put("rentAmount", change(LeaseTerms.rentOn(lease, history, effectiveOn), request.rentAmount()));
		}
		if (request.maintenanceCharge() != null) {
			changes.put("maintenanceCharge",
					change(LeaseTerms.maintenanceOn(lease, history, effectiveOn), request.maintenanceCharge()));
		}
		if (request.endOn() != null) {
			changes.put("endOn", change(lease.getEndOn(), request.endOn()));
		}
		if (request.dueDay() != null) {
			changes.put("dueDay", change(lease.getDueDay(), request.dueDay()));
		}
		if (request.noticeDays() != null) {
			changes.put("noticeDays", change(lease.getNoticeDays(), request.noticeDays()));
		}

		LeaseAmendment amendment = new LeaseAmendment();
		amendment.setLeaseId(leaseId);
		amendment.setEffectiveOn(effectiveOn);
		amendment.setKind(moneyChange ? AmendmentKind.RENT_REVISION
				: request.endOn() != null ? AmendmentKind.TERM_CHANGE : AmendmentKind.GENERAL);
		amendment.setRentAmount(request.rentAmount());
		amendment.setMaintenanceCharge(request.maintenanceCharge());
		amendment.setEndOn(request.endOn());
		amendment.setDueDay(request.dueDay());
		amendment.setNoticeDays(request.noticeDays());
		amendment.setReason(request.reason().trim());
		amendment.setChanges(objectMapper.writeValueAsString(changes));
		amendment.setApprovedBy(principal.id());
		amendmentRepository.save(amendment);

		// Non-money terms have no billing history to preserve, so they are applied to the lease directly;
		// the amendment row keeps the previous values.
		Map<String, Object> before = leaseService.snapshot(lease);
		if (request.endOn() != null) {
			lease.setEndOn(request.endOn());
		}
		if (request.dueDay() != null) {
			lease.setDueDay(request.dueDay());
		}
		if (request.noticeDays() != null) {
			lease.setNoticeDays(request.noticeDays());
		}
		leaseRepository.save(lease);
		Map<String, Object> after = new LinkedHashMap<>(leaseService.snapshot(lease));
		after.put("amendmentId", amendment.getId().toString());
		after.put("changes", changes);
		auditService.record("lease.amended", "Lease", lease.getId(), before, after);
		return amendment;
	}

	// ---- Renewal -------------------------------------------------------

	@Transactional(readOnly = true)
	public List<RenewalOffer> renewals(UUID leaseId) {
		return renewalRepository.findAllByLeaseIdOrderByCreatedAtDesc(leaseId);
	}

	@Transactional(readOnly = true)
	public List<RenewalOffer> renewals(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		leaseService.get(propertyId, leaseId, principal);
		return renewals(leaseId);
	}

	@Transactional
	public RenewalOffer offerRenewal(UUID propertyId, UUID leaseId, LifecycleDtos.RenewalRequest request,
			UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		requireStatus(lease, EnumSet.of(LeaseStatus.ACTIVE, LeaseStatus.MONTH_TO_MONTH),
				"Renewals can be offered on an active or month-to-month lease");
		if (renewalRepository.existsByLeaseIdAndStatus(leaseId, RenewalStatus.OFFERED)) {
			throw ApiException.conflict("RENEWAL_PENDING", "A renewal offer is already awaiting a response");
		}
		LocalDate defaultStart = lease.getEndOn().plusDays(1);
		if (lease.getStatus() == LeaseStatus.MONTH_TO_MONTH && defaultStart.isBefore(LocalDate.now())) {
			defaultStart = LocalDate.now().plusDays(1);
		}
		LocalDate startOn = request.startOn() == null ? defaultStart : request.startOn();
		LocalDate earliest = lease.getStatus() == LeaseStatus.MONTH_TO_MONTH
				? lease.getStartOn().plusDays(1) : lease.getEndOn().plusDays(1);
		if (startOn.isBefore(earliest)) {
			throw ApiException.badRequest("INVALID_RENEWAL_START", "The renewal must start after the current term ends");
		}
		if (!request.endOn().isAfter(startOn)) {
			throw ApiException.badRequest("INVALID_LEASE_DATES", "The end date must be after the start date");
		}
		if (request.respondBy().isAfter(startOn) || request.respondBy().isBefore(LocalDate.now())) {
			throw ApiException.badRequest("INVALID_RESPOND_BY",
					"The response deadline must be between today and the renewal start date");
		}

		RenewalOffer offer = new RenewalOffer();
		offer.setLeaseId(leaseId);
		offer.setStartOn(startOn);
		offer.setEndOn(request.endOn());
		offer.setRentAmount(request.rentAmount());
		offer.setMaintenanceCharge(request.maintenanceCharge() == null
				? lease.getMaintenanceCharge() : request.maintenanceCharge());
		offer.setDepositAmount(request.depositAmount() == null ? lease.getDepositAmount() : request.depositAmount());
		offer.setRespondBy(request.respondBy());
		offer.setNote(request.note());
		offer.setStatus(RenewalStatus.OFFERED);
		offer.setCreatedBy(principal.id());
		renewalRepository.save(offer);
		transition(lease, LeaseStatus.RENEWAL_OFFERED, "lease.renewal_offered", () -> { });
		auditService.record("renewal.offered", "RenewalOffer", offer.getId(), null, renewalSnapshot(offer));

		notificationService.notify(NotificationEvent.RENEWAL_OFFERED, notificationService.leaseTenants(leaseId),
				Map.of("unit", unitLabel(lease), "startOn", startOn, "endOn", offer.getEndOn(),
						"amount", offer.getRentAmount().stripTrailingZeros().toPlainString(),
						"respondBy", offer.getRespondBy()),
				"RenewalOffer", offer.getId(), "renewal:" + offer.getId());
		return offer;
	}

	@Transactional
	public RenewalOffer respondAsStaff(UUID propertyId, UUID leaseId, UUID offerId, boolean accept, String note,
			UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		return respond(lease, offerId, accept, note, principal.id());
	}

	/** Shared by staff (on the tenant's behalf) and the tenant portal; the caller has authorized the lease. */
	@Transactional
	public RenewalOffer respond(Lease lease, UUID offerId, boolean accept, String note, UUID actorId) {
		RenewalOffer offer = requireOffer(lease.getId(), offerId);
		if (offer.getStatus() != RenewalStatus.OFFERED) {
			throw ApiException.conflict("RENEWAL_NOT_OPEN", "This renewal offer has already been answered or withdrawn");
		}
		if (offer.getRespondBy().isBefore(LocalDate.now())) {
			throw ApiException.conflict("RENEWAL_EXPIRED", "The response deadline for this offer has passed");
		}
		Map<String, Object> before = renewalSnapshot(offer);
		offer.setRespondedAt(Instant.now());
		offer.setRespondedBy(actorId);
		if (note != null && !note.isBlank()) {
			offer.setNote(note.trim());
		}
		if (accept) {
			Lease successor = createSuccessor(lease, offer);
			offer.setStatus(RenewalStatus.ACCEPTED);
			offer.setSuccessorLeaseId(successor.getId());
		} else {
			offer.setStatus(RenewalStatus.DECLINED);
		}
		renewalRepository.save(offer);
		restoreAfterRenewal(lease);
		auditService.record(accept ? "renewal.accepted" : "renewal.declined", "RenewalOffer", offer.getId(), before,
				renewalSnapshot(offer));
		return offer;
	}

	@Transactional
	public RenewalOffer withdrawRenewal(UUID propertyId, UUID leaseId, UUID offerId, UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		RenewalOffer offer = requireOffer(leaseId, offerId);
		if (offer.getStatus() != RenewalStatus.OFFERED) {
			throw ApiException.conflict("RENEWAL_NOT_OPEN", "Only an open offer can be withdrawn");
		}
		Map<String, Object> before = renewalSnapshot(offer);
		offer.setStatus(RenewalStatus.WITHDRAWN);
		renewalRepository.save(offer);
		restoreAfterRenewal(lease);
		auditService.record("renewal.withdrawn", "RenewalOffer", offer.getId(), before, renewalSnapshot(offer));
		return offer;
	}

	@Transactional
	public Lease monthToMonth(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		requireStatus(lease, EnumSet.of(LeaseStatus.ACTIVE, LeaseStatus.RENEWAL_OFFERED),
				"Only an active lease can roll over to month-to-month");
		withdrawOpenOffers(leaseId);
		return transition(lease, LeaseStatus.MONTH_TO_MONTH, "lease.month_to_month", () -> { });
	}

	// ---- Move-out ------------------------------------------------------

	@Transactional
	public Lease moveOut(UUID propertyId, UUID leaseId, LifecycleDtos.MoveOutRequest request, UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		requireStatus(lease, LeaseService.OCCUPYING, "Only an occupied lease can be moved out");
		LocalDate movedOutOn = request.movedOutOn();
		if (movedOutOn.isBefore(lease.getStartOn()) || movedOutOn.isAfter(LocalDate.now())) {
			throw ApiException.badRequest("INVALID_MOVE_OUT_DATE",
					"The move-out date must be between the lease start and today");
		}
		withdrawOpenOffers(leaseId);
		for (Notice notice : noticeRepository.findAllByLeaseIdOrderByCreatedAtDesc(leaseId)) {
			if (notice.getStatus() == NoticeStatus.RECEIVED) {
				notice.setStatus(NoticeStatus.COMPLETED);
				noticeRepository.save(notice);
			}
		}
		Lease ended = transition(lease, LeaseStatus.ENDED, "lease.moved_out", () -> {
			lease.setMovedOutOn(movedOutOn);
			lease.setMoveOutNotes(request.notes());
		});
		leaseService.releaseUnitIfEmpty(propertyId, ended, principal);
		return ended;
	}

	// ---- Helpers -------------------------------------------------------

	private Lease createSuccessor(Lease current, RenewalOffer offer) {
		Lease next = new Lease();
		next.setPropertyId(current.getPropertyId());
		next.setUnitId(current.getUnitId());
		next.setAgreementType(current.getAgreementType());
		next.setStatus(LeaseStatus.PENDING_SIGNATURE);
		next.setSentForSignatureAt(Instant.now());
		next.setStartOn(offer.getStartOn());
		next.setEndOn(offer.getEndOn());
		next.setLockInMonths(current.getLockInMonths());
		next.setNoticeDays(current.getNoticeDays());
		next.setRentAmount(offer.getRentAmount());
		next.setDueDay(current.getDueDay());
		next.setEscalationPct(current.getEscalationPct());
		next.setDepositAmount(offer.getDepositAmount());
		next.setDepositMonths(current.getDepositMonths());
		next.setDepositRefundDays(current.getDepositRefundDays());
		next.setTdsApplicable(current.isTdsApplicable());
		next.setTdsRate(current.getTdsRate());
		next.setTdsDeductor(current.getTdsDeductor());
		next.setMaintenanceCharge(offer.getMaintenanceCharge());
		next.setMaintenanceIncluded(current.isMaintenanceIncluded());
		next.setProrationRule(current.getProrationRule());
		next.setLateFeeFlat(current.getLateFeeFlat());
		next.setLateFeePct(current.getLateFeePct());
		next.setGraceDays(current.getGraceDays());
		next.setPreviousLeaseId(current.getId());
		leaseRepository.save(next);

		for (LeaseParty party : partyRepository.findAllByLeaseIdOrderByCreatedAtAsc(current.getId())) {
			LeaseParty copy = new LeaseParty();
			copy.setLeaseId(next.getId());
			copy.setPersonId(party.getPersonId());
			copy.setPartyRole(party.getPartyRole());
			copy.setPortalAccess(party.isPortalAccess());
			copy.setOccupiesFrom(offer.getStartOn());
			copy.setPoliceVerificationDocumentId(party.getPoliceVerificationDocumentId());
			partyRepository.save(copy);
		}
		auditService.record("lease.created", "Lease", next.getId(), null, leaseService.snapshot(next));
		return next;
	}

	private void restoreAfterRenewal(Lease lease) {
		if (lease.getStatus() != LeaseStatus.RENEWAL_OFFERED) {
			return;
		}
		LeaseStatus back = lease.getEndOn().isBefore(LocalDate.now()) ? LeaseStatus.MONTH_TO_MONTH : LeaseStatus.ACTIVE;
		transition(lease, back, "lease.renewal_closed", () -> { });
	}

	private void withdrawOpenOffers(UUID leaseId) {
		for (RenewalOffer offer : renewalRepository.findAllByLeaseIdAndStatus(leaseId, RenewalStatus.OFFERED)) {
			offer.setStatus(RenewalStatus.WITHDRAWN);
			renewalRepository.save(offer);
			auditService.record("renewal.withdrawn", "RenewalOffer", offer.getId(), null, renewalSnapshot(offer));
		}
	}

	private Lease transition(Lease lease, LeaseStatus to, String action, Runnable mutation) {
		Map<String, Object> before = leaseService.snapshot(lease);
		mutation.run();
		lease.setStatus(to);
		leaseRepository.save(lease);
		auditService.record(action, "Lease", lease.getId(), before, leaseService.snapshot(lease));
		return lease;
	}

	private void requireStatus(Lease lease, Set<LeaseStatus> allowed, String message) {
		if (!allowed.contains(lease.getStatus())) {
			throw ApiException.conflict("INVALID_LEASE_STATE", message + " (current status " + lease.getStatus() + ")");
		}
	}

	private RenewalOffer requireOffer(UUID leaseId, UUID offerId) {
		return renewalRepository.findByIdAndLeaseId(offerId, leaseId)
				.orElseThrow(() -> ApiException.notFound("RENEWAL_NOT_FOUND", "Renewal offer not found"));
	}

	private String unitLabel(Lease lease) {
		return unitRepository.findById(lease.getUnitId()).map(unit -> unit.getLabel()).orElse("your unit");
	}

	private static Map<String, Object> change(Object from, Object to) {
		Map<String, Object> map = new LinkedHashMap<>();
		map.put("from", from == null ? null : from.toString());
		map.put("to", to == null ? null : to.toString());
		return map;
	}

	private Map<String, Object> renewalSnapshot(RenewalOffer offer) {
		return AuditService.snapshot(
				"leaseId", offer.getLeaseId(),
				"status", offer.getStatus().name(),
				"startOn", offer.getStartOn(),
				"endOn", offer.getEndOn(),
				"rentAmount", offer.getRentAmount(),
				"respondBy", offer.getRespondBy(),
				"successorLeaseId", Objects.toString(offer.getSuccessorLeaseId(), null));
	}
}
