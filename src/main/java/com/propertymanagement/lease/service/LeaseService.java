package com.propertymanagement.lease.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.iam.service.InvitationService;
import com.propertymanagement.lease.domain.Deposit;
import com.propertymanagement.lease.domain.DepositStatus;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.domain.Notice;
import com.propertymanagement.lease.domain.NoticeKind;
import com.propertymanagement.lease.domain.NoticeStatus;
import com.propertymanagement.lease.domain.PartyRole;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.domain.PoliceVerificationStatus;
import com.propertymanagement.lease.domain.ProrationRule;
import com.propertymanagement.lease.domain.TdsDeductor;
import com.propertymanagement.lease.repository.DepositRepository;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.lease.repository.NoticeRepository;
import com.propertymanagement.lease.repository.PersonRepository;
import com.propertymanagement.lease.web.dto.LeaseDtos;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.domain.UnitStatus;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.portfolio.service.OwnershipService;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.portfolio.service.UnitService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.common.events.MoneyEvents;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class LeaseService {

	static final Set<LeaseStatus> OCCUPYING = EnumSet.of(
			LeaseStatus.ACTIVE, LeaseStatus.RENEWAL_OFFERED, LeaseStatus.MONTH_TO_MONTH,
			LeaseStatus.NOTICE_GIVEN);
	private static final Set<LeaseStatus> EDITABLE = EnumSet.of(
			LeaseStatus.DRAFT, LeaseStatus.PENDING_SIGNATURE);
	private static final Set<PartyRole> TENANT_ROLES = EnumSet.of(
			PartyRole.PRIMARY_TENANT, PartyRole.CO_TENANT);
	private static final BigDecimal DEFAULT_TDS_RATE = new BigDecimal("10");

	private final LeaseRepository leaseRepository;
	private final LeasePartyRepository partyRepository;
	private final PersonRepository personRepository;
	private final DepositRepository depositRepository;
	private final NoticeRepository noticeRepository;
	private final UnitRepository unitRepository;
	private final PropertyService propertyService;
	private final UnitService unitService;
	private final OwnershipService ownershipService;
	private final AccessService accessService;
	private final AuditService auditService;
	private final AppUserRepository userRepository;
	private final InvitationService invitationService;
	private final ApplicationEventPublisher events;

	public LeaseService(LeaseRepository leaseRepository, LeasePartyRepository partyRepository,
			PersonRepository personRepository, DepositRepository depositRepository,
			NoticeRepository noticeRepository, UnitRepository unitRepository,
			PropertyService propertyService, UnitService unitService, OwnershipService ownershipService,
			AccessService accessService, AuditService auditService, AppUserRepository userRepository,
			InvitationService invitationService, ApplicationEventPublisher events) {
		this.events = events;
		this.leaseRepository = leaseRepository;
		this.partyRepository = partyRepository;
		this.personRepository = personRepository;
		this.depositRepository = depositRepository;
		this.noticeRepository = noticeRepository;
		this.unitRepository = unitRepository;
		this.propertyService = propertyService;
		this.unitService = unitService;
		this.ownershipService = ownershipService;
		this.accessService = accessService;
		this.auditService = auditService;
		this.userRepository = userRepository;
		this.invitationService = invitationService;
	}

	@Transactional(readOnly = true)
	public Page<Lease> list(UUID propertyId, LeaseStatus status, Pageable pageable,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return status == null
				? leaseRepository.findAllByPropertyId(propertyId, pageable)
				: leaseRepository.findAllByPropertyIdAndStatus(propertyId, status, pageable);
	}

	@Transactional(readOnly = true)
	public Lease get(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return require(propertyId, leaseId);
	}

	@Transactional(readOnly = true)
	public LeaseDtos.LeaseDetailResponse detail(UUID propertyId, UUID leaseId,
			UserPrincipal principal) {
		return detail(get(propertyId, leaseId, principal));
	}

	@Transactional(readOnly = true)
	public LeaseDtos.LeaseDetailResponse detail(Lease lease) {
		List<LeaseParty> parties = partyRepository.findAllByLeaseIdOrderByCreatedAtAsc(lease.getId());
		Map<UUID, Person> people = new LinkedHashMap<>();
		for (Person person : personRepository.findAllById(
				parties.stream().map(LeaseParty::getPersonId).distinct().toList())) {
			people.put(person.getId(), person);
		}
		List<LeaseDtos.PartyResponse> partyResponses = parties.stream()
				.map(party -> LeaseDtos.PartyResponse.from(party, people.get(party.getPersonId())))
				.toList();
		Deposit deposit = depositRepository.findByLeaseId(lease.getId()).orElse(null);
		List<LeaseDtos.NoticeResponse> notices = noticeRepository
				.findAllByLeaseIdOrderByCreatedAtDesc(lease.getId()).stream()
				.map(LeaseDtos.NoticeResponse::from)
				.toList();
		return new LeaseDtos.LeaseDetailResponse(LeaseDtos.LeaseResponse.from(lease),
				partyResponses, LeaseDtos.DepositResponse.from(deposit), notices);
	}

	@Transactional
	public Lease create(UUID propertyId, LeaseDtos.LeaseRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Property property = propertyService.require(propertyId);
		validate(request, propertyId);
		Lease lease = new Lease();
		lease.setPropertyId(propertyId);
		lease.setStatus(LeaseStatus.DRAFT);
		apply(lease, request, property);
		leaseRepository.save(lease);
		auditService.record("lease.created", "Lease", lease.getId(), null, snapshot(lease));
		return lease;
	}

	@Transactional
	public Lease update(UUID propertyId, UUID leaseId, LeaseDtos.LeaseRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		if (!EDITABLE.contains(lease.getStatus())) {
			throw ApiException.conflict("LEASE_NOT_EDITABLE",
					"Only draft or pending-signature leases can be edited");
		}
		Property property = propertyService.require(propertyId);
		validate(request, propertyId);
		Map<String, Object> before = snapshot(lease);
		apply(lease, request, property);
		leaseRepository.save(lease);
		auditService.record("lease.updated", "Lease", lease.getId(), before, snapshot(lease));
		return lease;
	}

	@Transactional
	public Lease activate(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		if (!EDITABLE.contains(lease.getStatus())) {
			throw ApiException.conflict("LEASE_NOT_ACTIVATABLE",
					"Only draft or pending-signature leases can be activated");
		}
		requirePrimaryTenant(lease.getId());
		ensureNoOverlappingLease(lease);

		OwnershipService.OwnershipSummary summary =
				ownershipService.summary(propertyId, lease.getStartOn(), principal);
		if (!summary.balanced()) {
			throw ApiException.conflict("OWNERSHIP_NOT_BALANCED",
					"Ownership shares for this property must total 100% before a lease can be activated"
							+ " (currently " + summary.totalSharePct().stripTrailingZeros().toPlainString() + "%)");
		}

		Map<String, Object> before = snapshot(lease);
		lease.setStatus(LeaseStatus.ACTIVE);
		lease.setSignedAt(Instant.now());
		leaseRepository.save(lease);
		unitService.changeStatus(propertyId, lease.getUnitId(), UnitStatus.OCCUPIED, principal);
		auditService.record("lease.activated", "Lease", lease.getId(), before, snapshot(lease));

		Deposit carried = lease.getPreviousLeaseId() == null ? null : carryOverDeposit(lease);
		if (carried == null && lease.getDepositAmount() != null && lease.getDepositAmount().signum() > 0
				&& depositRepository.findByLeaseId(lease.getId()).isEmpty()) {
			createDeposit(lease, lease.getDepositAmount(), lease.getStartOn(), null, principal,
					"Deposit recorded automatically on activation");
		}
		if (lease.getPreviousLeaseId() != null && !lease.getStartOn().isAfter(LocalDate.now())) {
			leaseRepository.findById(lease.getPreviousLeaseId())
					.filter(previous -> OCCUPYING.contains(previous.getStatus()))
					.ifPresent(previous -> {
						Map<String, Object> previousBefore = snapshot(previous);
						previous.setStatus(LeaseStatus.ENDED);
						leaseRepository.save(previous);
						auditService.record("lease.renewed", "Lease", previous.getId(), previousBefore,
								snapshot(previous));
					});
		}
		return lease;
	}

	/** A renewal keeps the deposit already held; it moves to the successor lease rather than being re-collected. */
	private Deposit carryOverDeposit(Lease successor) {
		Deposit deposit = depositRepository.findByLeaseId(successor.getPreviousLeaseId())
				.filter(found -> found.getStatus() == DepositStatus.HELD)
				.orElse(null);
		if (deposit == null || depositRepository.findByLeaseId(successor.getId()).isPresent()) {
			return null;
		}
		Map<String, Object> before = depositSnapshot(deposit);
		deposit.setLeaseId(successor.getId());
		deposit.setRefundDueOn(successor.getEndOn().plusDays(successor.getDepositRefundDays()));
		depositRepository.save(deposit);
		auditService.record("deposit.carried_over", "Deposit", deposit.getId(), before, depositSnapshot(deposit));
		events.publishEvent(new MoneyEvents.DepositCarriedOver(deposit.getId(), successor.getPreviousLeaseId(),
				successor.getId(), successor.getPropertyId(), successor.getUnitId(), deposit.getAmountHeld(),
				LocalDate.now()));
		return deposit;
	}

	@Transactional
	public Lease cancel(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		if (!EDITABLE.contains(lease.getStatus())) {
			throw ApiException.conflict("LEASE_NOT_CANCELLABLE",
					"Only draft or pending-signature leases can be cancelled");
		}
		Map<String, Object> before = snapshot(lease);
		lease.setStatus(LeaseStatus.CANCELLED);
		leaseRepository.save(lease);
		auditService.record("lease.cancelled", "Lease", lease.getId(), before, snapshot(lease));
		return lease;
	}

	@Transactional
	public Lease terminate(UUID propertyId, UUID leaseId, String reason, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		if (!OCCUPYING.contains(lease.getStatus())) {
			throw ApiException.conflict("LEASE_NOT_ACTIVE", "Only an active lease can be terminated");
		}
		Map<String, Object> before = snapshot(lease);
		lease.setStatus(LeaseStatus.TERMINATED);
		lease.setTerminatedAt(Instant.now());
		lease.setTerminatedReason(reason);
		leaseRepository.save(lease);
		auditService.record("lease.terminated", "Lease", lease.getId(), before, snapshot(lease));
		releaseUnitIfEmpty(propertyId, lease, principal);
		return lease;
	}

	// ---- Parties -------------------------------------------------------

	@Transactional(readOnly = true)
	public List<LeaseDtos.PartyResponse> listParties(UUID propertyId, UUID leaseId,
			UserPrincipal principal) {
		Lease lease = get(propertyId, leaseId, principal);
		Map<UUID, Person> people = peopleByParty(lease.getId());
		return partyRepository.findAllByLeaseIdOrderByCreatedAtAsc(lease.getId()).stream()
				.map(party -> LeaseDtos.PartyResponse.from(party, people.get(party.getPersonId())))
				.toList();
	}

	@Transactional
	public LeaseDtos.PartyResponse addParty(UUID propertyId, UUID leaseId,
			LeaseDtos.PartyRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		if (request.partyRole() == null) {
			throw ApiException.badRequest("PARTY_ROLE_REQUIRED", "Choose a party role");
		}
		if (request.partyRole() == PartyRole.PRIMARY_TENANT
				&& partyRepository.existsByLeaseIdAndPartyRole(leaseId, PartyRole.PRIMARY_TENANT)) {
			throw ApiException.conflict("PRIMARY_TENANT_EXISTS",
					"This lease already has a primary tenant");
		}
		if (request.portalAccess() && (request.email() == null || request.email().isBlank())
				&& (request.personId() == null)) {
			throw ApiException.badRequest("PORTAL_EMAIL_REQUIRED",
					"An email address is required to give a party portal access");
		}

		Person person = resolvePerson(request);
		validateTenantKyc(lease, request, person);
		if (partyRepository.findAllByLeaseIdOrderByCreatedAtAsc(leaseId).stream()
				.anyMatch(existing -> existing.getPersonId().equals(person.getId())
						&& existing.getPartyRole() == request.partyRole())) {
			throw ApiException.conflict("LEASE_PARTY_EXISTS",
					"This person already has that role on the lease");
		}

		LeaseParty party = new LeaseParty();
		party.setLeaseId(leaseId);
		party.setPersonId(person.getId());
		applyParty(party, request);
		partyRepository.save(party);
		auditService.record("lease.party_added", "LeaseParty", party.getId(), null,
				partySnapshot(party, person));
		return LeaseDtos.PartyResponse.from(party, person);
	}

	@Transactional
	public LeaseDtos.PartyResponse updateParty(UUID propertyId, UUID leaseId, UUID partyId,
			LeaseDtos.PartyRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		LeaseParty party = requireParty(leaseId, partyId);
		if (request.partyRole() == null) {
			throw ApiException.badRequest("PARTY_ROLE_REQUIRED", "Choose a party role");
		}
		if (request.partyRole() == PartyRole.PRIMARY_TENANT
				&& party.getPartyRole() != PartyRole.PRIMARY_TENANT
				&& partyRepository.existsByLeaseIdAndPartyRole(leaseId, PartyRole.PRIMARY_TENANT)) {
			throw ApiException.conflict("PRIMARY_TENANT_EXISTS",
					"This lease already has a primary tenant");
		}
		Person person = personRepository.findById(party.getPersonId())
				.orElseThrow(() -> ApiException.notFound("PERSON_NOT_FOUND", "Person not found"));
		applyPersonChanges(person, request);
		validateTenantKyc(lease, request, person);
		personRepository.save(person);
		applyParty(party, request);
		partyRepository.save(party);
		auditService.record("lease.party_updated", "LeaseParty", party.getId(), null,
				partySnapshot(party, person));
		return LeaseDtos.PartyResponse.from(party, person);
	}

	@Transactional
	public void removeParty(UUID propertyId, UUID leaseId, UUID partyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		require(propertyId, leaseId);
		LeaseParty party = requireParty(leaseId, partyId);
		if (party.getPartyRole() == PartyRole.PRIMARY_TENANT) {
			throw ApiException.conflict("PRIMARY_TENANT_REQUIRED",
					"A lease cannot lose its primary tenant; change the party role first");
		}
		Person person = personRepository.findById(party.getPersonId()).orElse(null);
		auditService.record("lease.party_removed", "LeaseParty", party.getId(),
				partySnapshot(party, person), null);
		partyRepository.delete(party);
	}

	@Transactional
	public LeaseDtos.PartyInviteResponse inviteParty(UUID propertyId, UUID leaseId, UUID partyId,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		require(propertyId, leaseId);
		LeaseParty party = requireParty(leaseId, partyId);
		if (!TENANT_ROLES.contains(party.getPartyRole())) {
			throw ApiException.badRequest("PORTAL_NOT_ALLOWED",
					"Only tenants and co-tenants can receive portal access");
		}
		if (!party.isPortalAccess()) {
			throw ApiException.badRequest("PORTAL_DISABLED",
					"Enable portal access on the party before inviting them");
		}
		Person person = personRepository.findById(party.getPersonId())
				.orElseThrow(() -> ApiException.notFound("PERSON_NOT_FOUND", "Person not found"));
		if (person.getEmail() == null || person.getEmail().isBlank()) {
			throw ApiException.badRequest("PORTAL_EMAIL_REQUIRED",
					"Add an email address to the person before inviting them");
		}

		if (person.getUserId() != null) {
			AppUser existing = userRepository.findById(person.getUserId())
					.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Linked user not found"));
			if (existing.getStatus() == UserStatus.INVITED) {
				String token = invitationService.create(existing.getId(), principal.id());
				return new LeaseDtos.PartyInviteResponse(party.getId(), existing.getId(), token);
			}
			throw ApiException.conflict("PORTAL_ALREADY_ACTIVE",
					"This tenant already has an active portal login");
		}

		String email = person.getEmail().trim().toLowerCase();
		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict("EMAIL_IN_USE",
					"A user with this email already exists; link the person to that account instead");
		}
		AppUser user = AppUser.invited(email, person.getFullName(), person.getPhone());
		userRepository.save(user);
		person.setUserId(user.getId());
		personRepository.save(person);
		String token = invitationService.create(user.getId(), principal.id());
		auditService.record("lease.party_invited", "LeaseParty", party.getId(), null,
				Map.of("personId", person.getId().toString(), "userId", user.getId().toString(),
						"email", email));
		return new LeaseDtos.PartyInviteResponse(party.getId(), user.getId(), token);
	}

	// ---- Deposits ------------------------------------------------------

	@Transactional
	public Deposit recordDeposit(UUID propertyId, UUID leaseId, LeaseDtos.DepositRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		if (depositRepository.findByLeaseId(leaseId).isPresent()) {
			throw ApiException.conflict("DEPOSIT_EXISTS", "This lease already has a deposit record");
		}
		if (request.amountHeld() == null || request.amountHeld().signum() <= 0) {
			throw ApiException.badRequest("INVALID_DEPOSIT_AMOUNT", "Deposit must be greater than zero");
		}
		if (request.receivedOn() == null) {
			throw ApiException.badRequest("DEPOSIT_DATE_REQUIRED", "The deposit received date is required");
		}
		return createDeposit(lease, request.amountHeld(), request.receivedOn(), request.refundDueOn(),
				principal, request.reference());
	}

	@Transactional
	public Deposit refundDeposit(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		return refundDeposit(propertyId, leaseId, null, principal);
	}

	@Transactional
	public Deposit refundDeposit(UUID propertyId, UUID leaseId, String reference, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		Deposit deposit = depositRepository.findByLeaseId(leaseId)
				.orElseThrow(() -> ApiException.notFound("DEPOSIT_NOT_FOUND",
						"No deposit is recorded for this lease"));
		if (deposit.getStatus() == DepositStatus.REFUNDED) {
			return deposit;
		}
		Map<String, Object> before = depositSnapshot(deposit);
		BigDecimal refund = deposit.refundable();
		deposit.setRefundAmount(refund);
		deposit.setStatus(DepositStatus.REFUNDED);
		deposit.setRefundedOn(LocalDate.now());
		deposit.setRefundReference(reference);
		depositRepository.save(deposit);
		auditService.record("deposit.refunded", "Deposit", deposit.getId(), before,
				depositSnapshot(deposit));
		if (refund.signum() > 0) {
			events.publishEvent(new MoneyEvents.DepositRefunded(deposit.getId(), leaseId, propertyId,
					lease.getUnitId(), refund, deposit.getRefundedOn()));
		}
		return deposit;
	}

	@Transactional(readOnly = true)
	public Deposit requireDeposit(UUID leaseId) {
		return depositRepository.findByLeaseId(leaseId)
				.orElseThrow(() -> ApiException.notFound("DEPOSIT_NOT_FOUND", "No deposit is recorded for this lease"));
	}

	// ---- Notices -------------------------------------------------------

	@Transactional
	public Notice createNotice(UUID propertyId, UUID leaseId, LeaseDtos.NoticeRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Lease lease = require(propertyId, leaseId);
		return raiseNotice(lease, request, principal);
	}

	@Transactional(readOnly = true)
	public List<Notice> listNotices(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		require(propertyId, leaseId);
		accessService.requireProperty(principal, propertyId);
		return noticeRepository.findAllByLeaseIdOrderByCreatedAtDesc(leaseId);
	}

	@Transactional
	public Notice withdrawNotice(UUID propertyId, UUID leaseId, UUID noticeId,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return withdrawNoticeInternal(require(propertyId, leaseId), noticeId, principal);
	}

	@Transactional
	Notice raiseNoticeForTenant(Lease lease, LeaseDtos.NoticeRequest request,
			UserPrincipal principal) {
		return raiseNotice(lease, request, principal);
	}

	@Transactional
	Notice withdrawNoticeForTenant(Lease lease, UUID noticeId, UserPrincipal principal) {
		return withdrawNoticeInternal(lease, noticeId, principal);
	}

	// ---- Shared helpers ------------------------------------------------

	@Transactional(readOnly = true)
	public Lease require(UUID propertyId, UUID leaseId) {
		return leaseRepository.findByIdAndPropertyId(leaseId, propertyId)
				.orElseThrow(() -> ApiException.notFound("LEASE_NOT_FOUND", "Lease not found"));
	}

	private LeaseParty requireParty(UUID leaseId, UUID partyId) {
		return partyRepository.findByIdAndLeaseId(partyId, leaseId)
				.orElseThrow(() -> ApiException.notFound("LEASE_PARTY_NOT_FOUND",
						"Lease party not found"));
	}

	void requirePrimaryTenant(UUID leaseId) {
		if (!partyRepository.existsByLeaseIdAndPartyRole(leaseId, PartyRole.PRIMARY_TENANT)) {
			throw ApiException.badRequest("PRIMARY_TENANT_REQUIRED",
					"Add a primary tenant before activating the lease");
		}
	}

	void ensureNoOverlappingLease(Lease lease) {
		boolean overlaps = leaseRepository.findAllByUnitIdAndStatusIn(lease.getUnitId(), OCCUPYING)
				.stream()
				.filter(other -> !other.getId().equals(lease.getId()))
				.anyMatch(other -> !other.getStartOn().isAfter(lease.getEndOn())
						&& !other.billingEnd().isBefore(lease.getStartOn()));
		if (overlaps) {
			throw ApiException.conflict("UNIT_ALREADY_LEASED",
					"The unit already has an active lease covering part of that period");
		}
	}

	void releaseUnitIfEmpty(UUID propertyId, Lease lease, UserPrincipal principal) {
		long remaining = leaseRepository.countByUnitIdAndStatusIn(lease.getUnitId(), OCCUPYING);
		if (remaining == 0) {
			Unit unit = unitRepository.findByIdAndPropertyId(lease.getUnitId(), propertyId).orElse(null);
			if (unit != null && unit.getStatus() == UnitStatus.OCCUPIED) {
				unitService.changeStatus(propertyId, unit.getId(), UnitStatus.MAKE_READY, principal);
			}
		}
	}

	private void validate(LeaseDtos.LeaseRequest request, UUID propertyId) {
		if (request.agreementType() == null) {
			throw ApiException.badRequest("AGREEMENT_TYPE_REQUIRED", "Choose an agreement type");
		}
		if (request.startOn() == null || request.endOn() == null) {
			throw ApiException.badRequest("LEASE_DATES_REQUIRED", "Start and end dates are required");
		}
		if (!request.endOn().isAfter(request.startOn())) {
			throw ApiException.badRequest("INVALID_LEASE_DATES", "The end date must be after the start date");
		}
		if (request.rentAmount() == null || request.rentAmount().signum() <= 0) {
			throw ApiException.badRequest("INVALID_RENT", "Rent must be greater than zero");
		}
		if (request.dueDay() != null && (request.dueDay() < 1 || request.dueDay() > 28)) {
			throw ApiException.badRequest("INVALID_DUE_DAY", "The rent due day must be between 1 and 28");
		}
		Unit unit = unitRepository.findByIdAndPropertyId(request.unitId(), propertyId)
				.orElseThrow(() -> ApiException.badRequest("INVALID_UNIT",
						"The unit does not exist in this property"));
		if (unit.getStatus() == UnitStatus.OFFLINE) {
			throw ApiException.badRequest("UNIT_OFFLINE", "This unit is marked offline");
		}
	}

	private void apply(Lease lease, LeaseDtos.LeaseRequest request, Property property) {
		lease.setUnitId(request.unitId());
		lease.setAgreementType(request.agreementType());
		lease.setStartOn(request.startOn());
		lease.setEndOn(request.endOn());
		lease.setLockInMonths(request.lockInMonths() == null ? 0 : request.lockInMonths());
		lease.setNoticeDays(request.noticeDays() == null ? property.getNoticeDays() : request.noticeDays());
		lease.setRentAmount(request.rentAmount());
		lease.setDueDay(request.dueDay() == null ? property.getDefaultDueDay() : request.dueDay());
		lease.setEscalationPct(request.escalationPct() == null ? BigDecimal.ZERO : request.escalationPct());
		lease.setDepositAmount(request.depositAmount() == null ? BigDecimal.ZERO : request.depositAmount());
		lease.setDepositMonths(request.depositMonths() == null
				? property.getDefaultDepositMonths() : request.depositMonths());
		lease.setDepositRefundDays(request.depositRefundDays() == null ? 30 : request.depositRefundDays());
		lease.setStampDuty(request.stampDuty() == null ? BigDecimal.ZERO : request.stampDuty());
		lease.setEstampRef(request.estampRef());
		lease.setRegistrationNo(request.registrationNo());
		lease.setRegisteredOn(request.registeredOn());
		boolean tds = Boolean.TRUE.equals(request.tdsApplicable());
		lease.setTdsApplicable(tds);
		lease.setTdsRate(tds ? (request.tdsRate() == null ? DEFAULT_TDS_RATE : request.tdsRate()) : null);
		lease.setTdsDeductor(tds && request.tdsDeductor() == null
				? TdsDeductor.TENANT : request.tdsDeductor() == null ? TdsDeductor.TENANT : request.tdsDeductor());
		lease.setMaintenanceCharge(request.maintenanceCharge() == null
				? BigDecimal.ZERO : request.maintenanceCharge());
		lease.setMaintenanceIncluded(Boolean.TRUE.equals(request.maintenanceIncluded()));
		lease.setProrationRule(request.prorationRule() == null
				? ProrationRule.ACTUAL_DAYS : request.prorationRule());
		lease.setLateFeeFlat(request.lateFeeFlat() == null
				? property.getLateFeeFlat() : request.lateFeeFlat());
		lease.setLateFeePct(request.lateFeePct() == null
				? property.getLateFeePct() : request.lateFeePct());
		lease.setGraceDays(request.graceDays() == null ? property.getGraceDays() : request.graceDays());
		lease.setKycWaiverReason(request.kycWaiverReason());
	}

	private Person resolvePerson(LeaseDtos.PartyRequest request) {
		if (request.personId() != null) {
			return personRepository.findById(request.personId())
					.orElseThrow(() -> ApiException.badRequest("INVALID_PERSON", "Person does not exist"));
		}
		if (request.fullName() == null || request.fullName().isBlank()) {
			throw ApiException.badRequest("PERSON_NAME_REQUIRED", "The person's full name is required");
		}
		if (request.email() != null && !request.email().isBlank()) {
			Person existing = personRepository
					.findFirstByEmailIgnoreCaseOrderByCreatedAtAsc(request.email().trim())
					.orElse(null);
			if (existing != null) {
				return existing;
			}
		}
		Person person = new Person();
		person.setFullName(request.fullName().trim());
		person.setEmail(request.email() == null ? null : request.email().trim().toLowerCase());
		person.setPhone(request.phone());
		person.setIdType(request.idType());
		person.setIdNumberEnc(request.idNumber());
		person.setPanEnc(request.pan() == null ? null : request.pan().trim().toUpperCase());
		person.setPoliceVerificationStatus(request.policeVerificationStatus() == null
				? PoliceVerificationStatus.NOT_REQUIRED : request.policeVerificationStatus());
		personRepository.save(person);
		auditService.record("person.created", "Person", person.getId(), null,
				Map.of("fullName", person.getFullName(),
						"email", person.getEmail() == null ? "" : person.getEmail(),
						"idType", person.getIdType() == null ? "" : person.getIdType().name()));
		return person;
	}

	private void validateTenantKyc(Lease lease, LeaseDtos.PartyRequest request, Person person) {
		if (TENANT_ROLES.contains(request.partyRole()) && lease.isTdsApplicable()
				&& (person.getPanEnc() == null || person.getPanEnc().isBlank())) {
			throw ApiException.badRequest("PAN_REQUIRED_FOR_TDS",
					"PAN is required for a tenant when TDS applies");
		}
		if (request.portalAccess() && (person.getEmail() == null || person.getEmail().isBlank())) {
			throw ApiException.badRequest("PORTAL_EMAIL_REQUIRED",
					"An email address is required to give a party portal access");
		}
	}

	private void applyParty(LeaseParty party, LeaseDtos.PartyRequest request) {
		party.setPartyRole(request.partyRole());
		party.setPortalAccess(request.portalAccess());
		party.setOccupiesFrom(request.occupiesFrom());
		party.setOccupiesTo(request.occupiesTo());
		party.setPoliceVerificationDocumentId(request.policeVerificationDocumentId());
	}

	private void applyPersonChanges(Person person, LeaseDtos.PartyRequest request) {
		if (request.fullName() != null && !request.fullName().isBlank()) {
			person.setFullName(request.fullName().trim());
		}
		if (request.email() != null && !request.email().isBlank()) {
			person.setEmail(request.email().trim().toLowerCase());
		}
		if (request.phone() != null) {
			person.setPhone(request.phone());
		}
		if (request.idType() != null) {
			person.setIdType(request.idType());
		}
		if (request.idNumber() != null) {
			person.setIdNumberEnc(request.idNumber());
		}
		if (request.pan() != null) {
			person.setPanEnc(request.pan().trim().toUpperCase());
		}
		if (request.policeVerificationStatus() != null) {
			person.setPoliceVerificationStatus(request.policeVerificationStatus());
		}
	}

	private Map<UUID, Person> peopleByParty(UUID leaseId) {
		List<LeaseParty> parties = partyRepository.findAllByLeaseIdOrderByCreatedAtAsc(leaseId);
		Map<UUID, Person> people = new LinkedHashMap<>();
		for (Person person : personRepository.findAllById(
				parties.stream().map(LeaseParty::getPersonId).distinct().toList())) {
			people.put(person.getId(), person);
		}
		return people;
	}

	private Deposit createDeposit(Lease lease, BigDecimal amount, LocalDate receivedOn,
			LocalDate refundDueOn, UserPrincipal principal, String reference) {
		Deposit deposit = new Deposit();
		deposit.setLeaseId(lease.getId());
		deposit.setAmountHeld(amount);
		deposit.setStatus(DepositStatus.HELD);
		deposit.setReceivedOn(receivedOn);
		deposit.setRefundDueOn(refundDueOn == null
				? lease.getEndOn().plusDays(lease.getDepositRefundDays()) : refundDueOn);
		deposit.setReference(reference);
		depositRepository.save(deposit);
		auditService.record("deposit.recorded", "Deposit", deposit.getId(), null,
				depositSnapshot(deposit));
		events.publishEvent(new MoneyEvents.DepositReceived(deposit.getId(), lease.getId(), lease.getPropertyId(),
				lease.getUnitId(), amount, receivedOn));
		return deposit;
	}

	private Notice raiseNotice(Lease lease, LeaseDtos.NoticeRequest request, UserPrincipal principal) {
		if (request.kind() == null) {
			throw ApiException.badRequest("NOTICE_KIND_REQUIRED", "Choose the notice type");
		}
		if (request.effectiveOn() == null) {
			throw ApiException.badRequest("NOTICE_DATE_REQUIRED", "The notice effective date is required");
		}
		if (request.effectiveOn().isBefore(lease.getStartOn())) {
			throw ApiException.badRequest("INVALID_NOTICE_DATE",
					"The notice cannot take effect before the lease starts");
		}
		if (!OCCUPYING.contains(lease.getStatus())) {
			throw ApiException.conflict("LEASE_NOT_ACTIVE",
					"Only an active lease can receive a notice");
		}
		if (request.raisedByPartyId() != null) {
			requireParty(lease.getId(), request.raisedByPartyId());
		}
		Notice notice = new Notice();
		notice.setLeaseId(lease.getId());
		notice.setRaisedByPartyId(request.raisedByPartyId());
		notice.setKind(request.kind());
		notice.setEffectiveOn(request.effectiveOn());
		notice.setStatus(NoticeStatus.RECEIVED);
		notice.setReason(request.reason());
		noticeRepository.save(notice);
		if (lease.getStatus() != LeaseStatus.NOTICE_GIVEN) {
			Map<String, Object> before = snapshot(lease);
			lease.setStatus(LeaseStatus.NOTICE_GIVEN);
			leaseRepository.save(lease);
			auditService.record("lease.notice_given", "Lease", lease.getId(), before, snapshot(lease));
		}
		auditService.record("notice.created", "Notice", notice.getId(), null,
				Map.of("leaseId", lease.getId().toString(), "kind", notice.getKind().name(),
						"effectiveOn", notice.getEffectiveOn().toString()));
		return notice;
	}

	private Notice withdrawNoticeInternal(Lease lease, UUID noticeId, UserPrincipal principal) {
		Notice notice = noticeRepository.findByIdAndLeaseId(noticeId, lease.getId())
				.orElseThrow(() -> ApiException.notFound("NOTICE_NOT_FOUND", "Notice not found"));
		if (notice.getStatus() != NoticeStatus.RECEIVED) {
			return notice;
		}
		notice.setStatus(NoticeStatus.WITHDRAWN);
		noticeRepository.save(notice);

		boolean anyReceived = noticeRepository.findAllByLeaseIdOrderByCreatedAtDesc(lease.getId())
				.stream().anyMatch(existing -> existing.getStatus() == NoticeStatus.RECEIVED);
		if (!anyReceived && lease.getStatus() == LeaseStatus.NOTICE_GIVEN) {
			Map<String, Object> before = snapshot(lease);
			lease.setStatus(LeaseStatus.ACTIVE);
			leaseRepository.save(lease);
			auditService.record("lease.notice_withdrawn", "Lease", lease.getId(), before, snapshot(lease));
		}
		auditService.record("notice.withdrawn", "Notice", notice.getId(),
				Map.of("status", NoticeStatus.RECEIVED.name()),
				Map.of("status", NoticeStatus.WITHDRAWN.name()));
		return notice;
	}

	Map<String, Object> snapshot(Lease lease) {
		return AuditService.snapshot(
				"unitId", lease.getUnitId(),
				"agreementType", lease.getAgreementType() == null ? null : lease.getAgreementType().name(),
				"status", lease.getStatus() == null ? null : lease.getStatus().name(),
				"startOn", lease.getStartOn(),
				"endOn", lease.getEndOn(),
				"rentAmount", lease.getRentAmount(),
				"depositAmount", lease.getDepositAmount(),
				"tdsApplicable", lease.isTdsApplicable());
	}

	private Map<String, Object> partySnapshot(LeaseParty party, Person person) {
		return AuditService.snapshot(
				"leaseId", party.getLeaseId(),
				"personId", party.getPersonId(),
				"partyRole", party.getPartyRole() == null ? null : party.getPartyRole().name(),
				"portalAccess", party.isPortalAccess(),
				"personName", person == null ? null : person.getFullName());
	}

	private Map<String, Object> depositSnapshot(Deposit deposit) {
		return AuditService.snapshot(
				"leaseId", deposit.getLeaseId(),
				"amountHeld", deposit.getAmountHeld(),
				"status", deposit.getStatus() == null ? null : deposit.getStatus().name(),
				"receivedOn", deposit.getReceivedOn(),
				"refundDueOn", deposit.getRefundDueOn(),
				"refundedOn", deposit.getRefundedOn());
	}
}
