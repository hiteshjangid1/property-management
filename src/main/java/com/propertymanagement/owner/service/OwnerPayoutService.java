package com.propertymanagement.owner.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.service.NumberSequenceService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.service.LedgerService;
import com.propertymanagement.owner.domain.OwnerPayout;
import com.propertymanagement.owner.domain.OwnerStatement;
import com.propertymanagement.owner.domain.PayoutMethod;
import com.propertymanagement.owner.domain.PayoutStatus;
import com.propertymanagement.owner.domain.StatementStatus;
import com.propertymanagement.owner.repository.OwnerPayoutRepository;
import com.propertymanagement.owner.repository.OwnerStatementRepository;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Records owner remittances and posts them to the ledger with their UTR. */
@Service
public class OwnerPayoutService {

	private final OwnerPayoutRepository payoutRepository;
	private final OwnerStatementRepository statementRepository;
	private final OwnerRepository ownerRepository;
	private final PropertyRepository propertyRepository;
	private final LedgerService ledgerService;
	private final NumberSequenceService numberSequenceService;
	private final AccessService accessService;
	private final AuditService auditService;

	public OwnerPayoutService(OwnerPayoutRepository payoutRepository,
			OwnerStatementRepository statementRepository, OwnerRepository ownerRepository,
			PropertyRepository propertyRepository, LedgerService ledgerService,
			NumberSequenceService numberSequenceService, AccessService accessService,
			AuditService auditService) {
		this.payoutRepository = payoutRepository;
		this.statementRepository = statementRepository;
		this.ownerRepository = ownerRepository;
		this.propertyRepository = propertyRepository;
		this.ledgerService = ledgerService;
		this.numberSequenceService = numberSequenceService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.PayoutResponse> list(UUID propertyId, UUID ownerId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return payoutRepository.findAllByOwnerIdAndPropertyIdOrderByCreatedAtDesc(ownerId, propertyId)
				.stream().map(OwnerPortalDtos.PayoutResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.PayoutResponse> listForOwner(UUID ownerId) {
		return payoutRepository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
				.map(OwnerPortalDtos.PayoutResponse::from).toList();
	}

	@Transactional
	public OwnerPortalDtos.PayoutResponse create(UUID propertyId, UUID ownerId,
			OwnerPortalDtos.PayoutRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		requireOwner(ownerId);
		requireProperty(propertyId);
		if (request.amount() == null || request.amount().signum() <= 0) {
			throw ApiException.badRequest("INVALID_PAYOUT_AMOUNT", "Payout amount must be greater than zero");
		}
		if (request.method() == null) {
			throw ApiException.badRequest("PAYOUT_METHOD_REQUIRED", "Choose a payout method");
		}
		OwnerStatement statement = null;
		if (request.statementId() != null) {
			statement = statementRepository.findByIdAndOwnerId(request.statementId(), ownerId)
					.filter(found -> found.getPropertyId().equals(propertyId))
					.orElseThrow(() -> ApiException.badRequest("STATEMENT_NOT_FOUND",
							"Statement does not belong to this owner and property"));
			if (statement.getStatus() != StatementStatus.PUBLISHED) {
				throw ApiException.badRequest("STATEMENT_NOT_PUBLISHED",
						"Publish the statement before linking a payout to it");
			}
		}

		LocalDate paidOn = request.paidOn();
		PayoutStatus status = paidOn == null ? PayoutStatus.SCHEDULED : PayoutStatus.PAID;
		String reference = trimToNull(request.reference());
		validateReference(status, request.method(), reference);

		OwnerPayout payout = new OwnerPayout();
		payout.setOwnerId(ownerId);
		payout.setPropertyId(propertyId);
		payout.setStatementId(statement == null ? null : statement.getId());
		payout.setAmount(request.amount());
		payout.setMethod(request.method());
		payout.setReference(reference);
		payout.setStatus(status);
		payout.setScheduledFor(request.scheduledFor());
		payout.setPaidOn(paidOn);
		payout.setPayoutNo(numberSequenceService.next("PY", paidOn == null
				? (request.scheduledFor() == null ? LocalDate.now() : request.scheduledFor()) : paidOn));
		payoutRepository.save(payout);
		if (status == PayoutStatus.PAID) {
			post(payout, principal.id());
		}
		auditService.record("owner_payout.created", "OwnerPayout", payout.getId(), null,
				Map.of("payoutNo", payout.getPayoutNo(), "amount", payout.getAmount(),
						"status", payout.getStatus().name()));
		return OwnerPortalDtos.PayoutResponse.from(payout);
	}

	@Transactional
	public OwnerPortalDtos.PayoutResponse pay(UUID propertyId, UUID payoutId,
			OwnerPortalDtos.PayPayoutRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		OwnerPayout payout = payoutRepository.findByIdAndPropertyId(payoutId, propertyId)
				.orElseThrow(() -> ApiException.notFound("PAYOUT_NOT_FOUND", "Payout not found"));
		if (payout.getStatus() == PayoutStatus.PAID) {
			return OwnerPortalDtos.PayoutResponse.from(payout);
		}
		if (payout.getStatus() == PayoutStatus.CANCELLED) {
			throw ApiException.conflict("PAYOUT_CANCELLED", "A cancelled payout cannot be paid");
		}
		LocalDate paidOn = request.paidOn() == null ? LocalDate.now() : request.paidOn();
		String reference = trimToNull(request.reference()) == null ? payout.getReference()
				: trimToNull(request.reference());
		validateReference(PayoutStatus.PAID, payout.getMethod(), reference);
		payout.setPaidOn(paidOn);
		payout.setReference(reference);
		payout.setStatus(PayoutStatus.PAID);
		payoutRepository.save(payout);
		post(payout, principal.id());
		auditService.record("owner_payout.paid", "OwnerPayout", payout.getId(), null,
				Map.of("payoutNo", payout.getPayoutNo(), "amount", payout.getAmount(),
						"reference", reference == null ? "" : reference));
		return OwnerPortalDtos.PayoutResponse.from(payout);
	}

	@Transactional
	public OwnerPortalDtos.PayoutResponse cancel(UUID propertyId, UUID payoutId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		OwnerPayout payout = payoutRepository.findByIdAndPropertyId(payoutId, propertyId)
				.orElseThrow(() -> ApiException.notFound("PAYOUT_NOT_FOUND", "Payout not found"));
		if (payout.getStatus() == PayoutStatus.PAID) {
			throw ApiException.conflict("PAYOUT_ALREADY_PAID", "A paid payout cannot be cancelled");
		}
		payout.setStatus(PayoutStatus.CANCELLED);
		payoutRepository.save(payout);
		auditService.record("owner_payout.cancelled", "OwnerPayout", payout.getId(), null,
				Map.of("payoutNo", payout.getPayoutNo()));
		return OwnerPortalDtos.PayoutResponse.from(payout);
	}

	private void post(OwnerPayout payout, UUID actorId) {
		String cashAccount = payout.getMethod() == PayoutMethod.CASH ? AccountCodes.CASH : AccountCodes.BANK;
		String description = "Owner payout " + payout.getPayoutNo()
				+ (payout.getReference() == null ? "" : " (" + payout.getReference() + ")");
		var entry = ledgerService.post("OWNER_PAYOUT:" + payout.getId(), "OWNER_PAYOUT", payout.getId(),
				payout.getPaidOn(), description, payout.getPropertyId(), actorId,
				List.of(LedgerService.PostingLine.debit(AccountCodes.OWNER_PAYABLE, payout.getAmount(),
								description, payout.getPropertyId(), null),
						LedgerService.PostingLine.credit(cashAccount, payout.getAmount(),
								description, payout.getPropertyId(), null)));
		payout.setJournalEntryId(entry == null ? null : entry.getId());
		payoutRepository.save(payout);
	}

	private void validateReference(PayoutStatus status, PayoutMethod method, String reference) {
		if (status == PayoutStatus.PAID && method != PayoutMethod.CASH && reference == null) {
			throw ApiException.badRequest("PAYOUT_REFERENCE_REQUIRED",
					"A UTR or payment reference is required for a paid payout");
		}
	}

	private Owner requireOwner(UUID ownerId) {
		return ownerRepository.findById(ownerId)
				.orElseThrow(() -> ApiException.notFound("OWNER_NOT_FOUND", "Owner not found"));
	}

	private void requireProperty(UUID propertyId) {
		if (!propertyRepository.existsById(propertyId)) {
			throw ApiException.notFound("PROPERTY_NOT_FOUND", "Property not found");
		}
	}

	private static String trimToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
