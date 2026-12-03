package com.propertymanagement.billing.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.domain.Money;
import com.propertymanagement.billing.domain.PaymentMethod;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.ReceiptAllocationRepository;
import com.propertymanagement.billing.repository.ReceiptRepository;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.service.DocumentService;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.service.LeaseService;
import com.propertymanagement.payments.gateway.PaymentGateway;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.common.events.MoneyEvents;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ReceiptService {

	private final ReceiptRepository receiptRepository;
	private final ReceiptAllocationRepository allocationRepository;
	private final AllocationService allocationService;
	private final InvoiceService invoiceService;
	private final NumberSequenceService numberSequenceService;
	private final LeaseService leaseService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final DocumentService documentService;
	private final PaymentGateway paymentGateway;
	private final AuditService auditService;
	private final NotificationService notificationService;
	private final ApplicationEventPublisher events;

	public ReceiptService(ReceiptRepository receiptRepository, ReceiptAllocationRepository allocationRepository,
			AllocationService allocationService, InvoiceService invoiceService,
			NumberSequenceService numberSequenceService, LeaseService leaseService,
			PropertyService propertyService, AccessService accessService, DocumentService documentService,
			PaymentGateway paymentGateway, AuditService auditService, NotificationService notificationService,
			ApplicationEventPublisher events) {
		this.notificationService = notificationService;
		this.events = events;
		this.receiptRepository = receiptRepository;
		this.allocationRepository = allocationRepository;
		this.allocationService = allocationService;
		this.invoiceService = invoiceService;
		this.numberSequenceService = numberSequenceService;
		this.leaseService = leaseService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.documentService = documentService;
		this.paymentGateway = paymentGateway;
		this.auditService = auditService;
	}

	// ---- Queries -------------------------------------------------------

	@Transactional(readOnly = true)
	public Page<Receipt> list(UUID propertyId, UUID leaseId, boolean unappliedOnly, Pageable pageable,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		if (unappliedOnly) {
			return receiptRepository.findAllByPropertyIdAndStatusAndUnappliedAmountGreaterThan(propertyId,
					ReceiptStatus.CLEARED, BigDecimal.ZERO, pageable);
		}
		return leaseId == null
				? receiptRepository.findAllByPropertyId(propertyId, pageable)
				: receiptRepository.findAllByPropertyIdAndLeaseId(propertyId, leaseId, pageable);
	}

	@Transactional(readOnly = true)
	public BillingDtos.ReceiptDetailResponse detail(UUID propertyId, UUID receiptId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return detail(require(propertyId, receiptId));
	}

	@Transactional(readOnly = true)
	public BillingDtos.ReceiptDetailResponse detail(Receipt receipt) {
		return new BillingDtos.ReceiptDetailResponse(BillingDtos.ReceiptResponse.from(receipt),
				allocationRepository.findAllByReceiptIdOrderByCreatedAtAsc(receipt.getId()).stream()
						.map(BillingDtos.AllocationResponse::from).toList());
	}

	// ---- Recording -----------------------------------------------------

	@Transactional
	public Receipt record(UUID propertyId, UUID leaseId, BillingDtos.ReceiptRequest request,
			UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		if (request.method().isSystemOnly()) {
			throw ApiException.badRequest("RECEIPT_METHOD_NOT_MANUAL",
					"Gateway and deposit-adjustment receipts are created by their own flows, not recorded manually");
		}
		if (request.method().requiresReference()
				&& (request.reference() == null || request.reference().isBlank())) {
			throw ApiException.badRequest("PAYMENT_REFERENCE_REQUIRED",
					"Cheque number, UPI reference or bank transaction id is required");
		}
		if (request.receivedOn().isAfter(LocalDate.now())) {
			throw ApiException.badRequest("INVALID_RECEIVED_DATE", "The received date cannot be in the future");
		}
		Receipt existing = findIdempotent(request.idempotencyKey(), leaseId);
		if (existing != null) {
			return existing;
		}
		requireReceivable(lease);

		Receipt receipt = newReceipt(lease, request.method(), request.amount(), request.receivedOn(),
				request.reference(), request.idempotencyKey(), principal.id());
		if (request.allocations() != null && !request.allocations().isEmpty()) {
			allocationService.allocateExplicit(receipt, request.allocations());
		} else {
			allocationService.allocateAuto(receipt);
		}
		notifyIssued(receipt);
		return receipt;
	}

	/** Tenant checkout through the gateway port. A failed payment records nothing but an audit event. */
	@Transactional
	public Receipt payOnline(Lease lease, BillingDtos.TenantPaymentRequest request, UserPrincipal principal) {
		Receipt existing = findIdempotent(request.idempotencyKey(), lease.getId());
		if (existing != null) {
			return existing;
		}
		requireReceivable(lease);
		var target = request.invoiceId() == null ? null
				: invoiceService.require(lease.getPropertyId(), request.invoiceId());
		if (target != null && (!target.getLeaseId().equals(lease.getId()) || !target.isCollectible())) {
			throw ApiException.badRequest("INVALID_INVOICE", "Choose an open invoice on this lease");
		}
		String description = "Rent payment for lease " + lease.getId()
				+ (Boolean.TRUE.equals(request.simulateFailure()) ? " " + PaymentGateway.SIMULATE_FAILURE : "");
		PaymentGateway.PaymentIntent intent = paymentGateway.createPayment(new PaymentGateway.PaymentRequest(
				request.invoiceId(), Money.round(request.amount()), "INR", description));
		if (intent.status() != PaymentGateway.PaymentStatus.SUCCEEDED) {
			auditService.record("payment.failed", "Lease", lease.getId(), null,
					Map.of("gatewayReference", intent.gatewayReference(), "amount", intent.amount()));
			throw new ApiException(HttpStatus.PAYMENT_REQUIRED, "PAYMENT_FAILED",
					"The payment was not completed; no money was taken");
		}
		Receipt receipt = newReceipt(lease, PaymentMethod.GATEWAY, request.amount(), LocalDate.now(),
				null, request.idempotencyKey(), principal.id());
		receipt.setGatewayReference(intent.gatewayReference());
		receiptRepository.save(receipt);
		if (target != null) {
			BigDecimal first = receipt.getUnappliedAmount().min(target.balance());
			allocationService.allocateExplicit(receipt,
					List.of(new BillingDtos.AllocationRequest(target.getId(), first)));
		}
		allocationService.allocateAuto(receipt);
		notifyIssued(receipt);
		return receipt;
	}

	/**
	 * Money taken from the security deposit at move-out. Allocated to the given invoice first, then
	 * oldest-due; the caller guarantees the amount does not exceed what is owed.
	 */
	@Transactional
	public Receipt depositAdjustment(Lease lease, BigDecimal amount, UUID firstInvoiceId, UserPrincipal principal) {
		Receipt receipt = newReceipt(lease, PaymentMethod.DEPOSIT_ADJUSTMENT, amount, LocalDate.now(),
				"Security deposit adjustment", null, principal.id());
		if (firstInvoiceId != null) {
			var invoice = invoiceService.require(lease.getPropertyId(), firstInvoiceId);
			BigDecimal first = receipt.getUnappliedAmount().min(invoice.balance());
			if (first.signum() > 0) {
				allocationService.allocateExplicit(receipt,
						List.of(new BillingDtos.AllocationRequest(firstInvoiceId, first)));
			}
		}
		allocationService.allocateAuto(receipt);
		return receipt;
	}

	@Transactional
	public Receipt applyCredit(UUID propertyId, UUID receiptId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Receipt receipt = require(propertyId, receiptId);
		if (receipt.getStatus() != ReceiptStatus.CLEARED) {
			throw ApiException.conflict("RECEIPT_NOT_CLEARED", "Only cleared receipts can be applied");
		}
		allocationService.allocateAuto(receipt);
		return receipt;
	}

	// ---- Bounce and reversal ------------------------------------------

	@Transactional
	public Receipt bounce(UUID propertyId, UUID receiptId, BillingDtos.BounceRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Receipt receipt = require(propertyId, receiptId);
		if (receipt.getMethod() != PaymentMethod.CHEQUE) {
			throw ApiException.badRequest("NOT_A_CHEQUE", "Only cheque receipts can bounce; reverse other receipts");
		}
		requireCleared(receipt);
		Map<String, Object> before = snapshot(receipt);
		BigDecimal unwound = allocationService.unwind(receipt);
		receipt.setStatus(ReceiptStatus.BOUNCED);
		receipt.setReversalReason(request.reason().trim());
		receipt.setReversedAt(Instant.now());
		receiptRepository.save(receipt);
		Map<String, Object> after = new java.util.LinkedHashMap<>(snapshot(receipt));
		after.put("unwound", unwound);
		auditService.record("receipt.bounced", "Receipt", receipt.getId(), before, after);
		events.publishEvent(new MoneyEvents.ReceiptReversed(receipt.getId()));

		if (request.bounceFee() != null && request.bounceFee().signum() > 0) {
			Lease lease = leaseService.require(propertyId, receipt.getLeaseId());
			invoiceService.chargeBounceFee(lease, request.bounceFee(), receipt.getReceiptNo());
		}
		allocationService.applyCredit(receipt.getLeaseId());
		return receipt;
	}

	@Transactional
	public Receipt reverse(UUID propertyId, UUID receiptId, String reason, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Receipt receipt = require(propertyId, receiptId);
		requireCleared(receipt);
		if (receipt.getMethod() == PaymentMethod.DEPOSIT_ADJUSTMENT) {
			throw ApiException.conflict("DEPOSIT_ADJUSTMENT_FINAL",
					"Deposit adjustments are part of a settled deposit disposition and cannot be reversed");
		}
		if (receipt.getMethod() == PaymentMethod.GATEWAY) {
			PaymentGateway.RefundResult refund = paymentGateway.refund(new PaymentGateway.RefundRequest(
					receipt.getGatewayReference(), receipt.getAmount(), reason));
			if (refund.status() != PaymentGateway.RefundStatus.SUCCEEDED) {
				throw ApiException.conflict("REFUND_FAILED",
						"The gateway refused the refund: " + refund.failureReason());
			}
		}
		Map<String, Object> before = snapshot(receipt);
		BigDecimal unwound = allocationService.unwind(receipt);
		receipt.setStatus(ReceiptStatus.REVERSED);
		receipt.setReversalReason(reason.trim());
		receipt.setReversedAt(Instant.now());
		receiptRepository.save(receipt);
		Map<String, Object> after = new java.util.LinkedHashMap<>(snapshot(receipt));
		after.put("unwound", unwound);
		auditService.record("receipt.reversed", "Receipt", receipt.getId(), before, after);
		events.publishEvent(new MoneyEvents.ReceiptReversed(receipt.getId()));
		allocationService.applyCredit(receipt.getLeaseId());
		return receipt;
	}

	@Transactional
	public Receipt attachProof(UUID propertyId, UUID receiptId, MultipartFile file, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Receipt receipt = require(propertyId, receiptId);
		Document document = documentService.uploadFor(Document.OWNER_RECEIPT, receipt.getId(),
				"receipts/" + receipt.getId(), "PAYMENT_PROOF", file, principal.id());
		receipt.setProofDocumentId(document.getId());
		receiptRepository.save(receipt);
		auditService.record("receipt.proof_attached", "Receipt", receipt.getId(), null,
				Map.of("documentId", document.getId().toString()));
		return receipt;
	}

	// ---- Tenant views --------------------------------------------------

	@Transactional(readOnly = true)
	public List<Receipt> forLease(UUID leaseId) {
		return receiptRepository.findAllByLeaseIdOrderByReceivedOnDescCreatedAtDesc(leaseId);
	}

	// ---- Helpers -------------------------------------------------------

	@Transactional(readOnly = true)
	public Receipt require(UUID propertyId, UUID receiptId) {
		return receiptRepository.findByIdAndPropertyId(receiptId, propertyId)
				.orElseThrow(() -> ApiException.notFound("RECEIPT_NOT_FOUND", "Receipt not found"));
	}

	private Receipt findIdempotent(String key, UUID leaseId) {
		if (key == null || key.isBlank()) {
			return null;
		}
		return receiptRepository.findByIdempotencyKey(key.trim())
				.map(existing -> {
					if (!existing.getLeaseId().equals(leaseId)) {
						throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED",
								"This idempotency key was already used for another lease");
					}
					return existing;
				})
				.orElse(null);
	}

	private void requireReceivable(Lease lease) {
		if (lease.getStatus() == LeaseStatus.DRAFT || lease.getStatus() == LeaseStatus.PENDING_SIGNATURE
				|| lease.getStatus() == LeaseStatus.CANCELLED) {
			throw ApiException.conflict("LEASE_NOT_BILLABLE", "Payments can only be recorded on a signed lease");
		}
	}

	private void requireCleared(Receipt receipt) {
		if (receipt.getStatus() != ReceiptStatus.CLEARED) {
			throw ApiException.conflict("RECEIPT_NOT_CLEARED", "This receipt has already been bounced or reversed");
		}
	}

	private Receipt newReceipt(Lease lease, PaymentMethod method, BigDecimal amount, LocalDate receivedOn,
			String reference, String idempotencyKey, UUID recordedBy) {
		if (amount == null || amount.signum() <= 0) {
			throw ApiException.badRequest("INVALID_AMOUNT", "The amount must be positive");
		}
		Receipt receipt = new Receipt();
		receipt.setId(UUID.randomUUID());
		receipt.setPropertyId(lease.getPropertyId());
		receipt.setLeaseId(lease.getId());
		receipt.setMethod(method);
		receipt.setStatus(ReceiptStatus.CLEARED);
		receipt.setAmount(Money.round(amount));
		receipt.setUnappliedAmount(Money.round(amount));
		receipt.setReceivedOn(receivedOn);
		receipt.setReference(reference == null || reference.isBlank() ? null : reference.trim());
		receipt.setIdempotencyKey(idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.trim());
		receipt.setRecordedBy(recordedBy);
		receipt.setReceiptNo(numberSequenceService.next("RCT", receivedOn));
		receiptRepository.save(receipt);
		auditService.record("receipt.recorded", "Receipt", receipt.getId(), null, snapshot(receipt));
		events.publishEvent(new MoneyEvents.ReceiptRecorded(receipt.getId()));
		return receipt;
	}

	private void notifyIssued(Receipt receipt) {
		notificationService.notify(NotificationEvent.RECEIPT_ISSUED, notificationService.leaseTenants(receipt.getLeaseId()),
				Map.of("amount", receipt.getAmount().stripTrailingZeros().toPlainString(),
						"receivedOn", receipt.getReceivedOn(), "method", receipt.getMethod().name().replace('_', ' '),
						"receiptNo", receipt.getReceiptNo()),
				"Receipt", receipt.getId(), "receipt:" + receipt.getId());
	}

	private Map<String, Object> snapshot(Receipt receipt) {
		return AuditService.snapshot(
				"receiptNo", receipt.getReceiptNo(),
				"leaseId", receipt.getLeaseId(),
				"method", receipt.getMethod().name(),
				"status", receipt.getStatus().name(),
				"amount", receipt.getAmount(),
				"unapplied", receipt.getUnappliedAmount(),
				"receivedOn", receipt.getReceivedOn(),
				"reference", receipt.getReference());
	}
}
