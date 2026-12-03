package com.propertymanagement.billing.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptAllocation;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.repository.ReceiptAllocationRepository;
import com.propertymanagement.billing.repository.ReceiptRepository;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.common.events.MoneyEvents;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The only place that moves money between receipts and invoices. Every allocation is bounded by
 * both the receipt's unapplied amount and the invoice balance, so a receipt can never be applied
 * twice and an invoice can never be overpaid.
 */
@Service
public class AllocationService {

	static final Set<InvoiceStatus> COLLECTIBLE = EnumSet.of(InvoiceStatus.OPEN, InvoiceStatus.PARTIALLY_PAID);

	private final InvoiceRepository invoiceRepository;
	private final ReceiptRepository receiptRepository;
	private final ReceiptAllocationRepository allocationRepository;
	private final AuditService auditService;
	private final ApplicationEventPublisher events;

	public AllocationService(InvoiceRepository invoiceRepository, ReceiptRepository receiptRepository,
			ReceiptAllocationRepository allocationRepository, AuditService auditService,
			ApplicationEventPublisher events) {
		this.events = events;
		this.invoiceRepository = invoiceRepository;
		this.receiptRepository = receiptRepository;
		this.allocationRepository = allocationRepository;
		this.auditService = auditService;
	}

	/** Oldest-due-first allocation of whatever the receipt still has unapplied. */
	@Transactional
	public List<ReceiptAllocation> allocateAuto(Receipt receipt) {
		List<ReceiptAllocation> created = new ArrayList<>();
		if (receipt.getStatus() != ReceiptStatus.CLEARED) {
			return created;
		}
		for (Invoice invoice : invoiceRepository
				.findAllByLeaseIdAndStatusInOrderByDueOnAscCreatedAtAsc(receipt.getLeaseId(), COLLECTIBLE)) {
			if (receipt.getUnappliedAmount().signum() <= 0) {
				break;
			}
			BigDecimal amount = receipt.getUnappliedAmount().min(invoice.balance());
			if (amount.signum() > 0) {
				created.add(apply(receipt, invoice, amount));
			}
		}
		receiptRepository.save(receipt);
		return created;
	}

	@Transactional
	public List<ReceiptAllocation> allocateExplicit(Receipt receipt, List<BillingDtos.AllocationRequest> requests) {
		BigDecimal requested = requests.stream()
				.map(BillingDtos.AllocationRequest::amount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		if (requested.compareTo(receipt.getUnappliedAmount()) > 0) {
			throw ApiException.badRequest("ALLOCATION_EXCEEDS_RECEIPT",
					"Allocations cannot exceed the amount received");
		}
		Set<UUID> seen = new HashSet<>();
		List<ReceiptAllocation> created = new ArrayList<>();
		for (BillingDtos.AllocationRequest request : requests) {
			if (!seen.add(request.invoiceId())) {
				throw ApiException.badRequest("DUPLICATE_ALLOCATION", "Allocate to each invoice only once");
			}
			Invoice invoice = invoiceRepository.findById(request.invoiceId())
					.filter(found -> found.getLeaseId().equals(receipt.getLeaseId()))
					.orElseThrow(() -> ApiException.badRequest("INVALID_INVOICE",
							"The invoice does not belong to this lease"));
			if (!invoice.isCollectible()) {
				throw ApiException.conflict("INVOICE_NOT_COLLECTIBLE",
						"Invoice " + invoice.getInvoiceNo() + " is not open");
			}
			if (request.amount().compareTo(invoice.balance()) > 0) {
				throw ApiException.badRequest("ALLOCATION_EXCEEDS_BALANCE",
						"Allocation exceeds the balance of invoice " + invoice.getInvoiceNo());
			}
			created.add(apply(receipt, invoice, request.amount()));
		}
		receiptRepository.save(receipt);
		return created;
	}

	/** Apply any credit (overpayments, advance rent) held on the lease to its open invoices. */
	@Transactional
	public BigDecimal applyCredit(UUID leaseId) {
		BigDecimal applied = BigDecimal.ZERO;
		for (Receipt receipt : receiptRepository
				.findAllByLeaseIdAndStatusAndUnappliedAmountGreaterThanOrderByReceivedOnAscCreatedAtAsc(
						leaseId, ReceiptStatus.CLEARED, BigDecimal.ZERO)) {
			for (ReceiptAllocation allocation : allocateAuto(receipt)) {
				applied = applied.add(allocation.getAmount());
			}
		}
		return applied;
	}

	@Transactional(readOnly = true)
	public BigDecimal creditFor(UUID leaseId) {
		return receiptRepository
				.findAllByLeaseIdAndStatusAndUnappliedAmountGreaterThanOrderByReceivedOnAscCreatedAtAsc(
						leaseId, ReceiptStatus.CLEARED, BigDecimal.ZERO)
				.stream()
				.map(Receipt::getUnappliedAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/** Undo every live allocation of a receipt; the receipt keeps none of its money as credit. */
	@Transactional
	public BigDecimal unwind(Receipt receipt) {
		BigDecimal unwound = BigDecimal.ZERO;
		for (ReceiptAllocation allocation : allocationRepository.findAllByReceiptIdAndReversedFalse(receipt.getId())) {
			Invoice invoice = invoiceRepository.findById(allocation.getInvoiceId())
					.orElseThrow(() -> new IllegalStateException("Allocated invoice is missing"));
			invoice.reversePayment(allocation.getAmount());
			invoiceRepository.save(invoice);
			allocation.setReversed(true);
			allocationRepository.save(allocation);
			events.publishEvent(new MoneyEvents.AllocationReversed(allocation.getId()));
			unwound = unwound.add(allocation.getAmount());
			auditService.record("receipt.allocation_reversed", "Invoice", invoice.getId(), null,
					Map.of("receiptId", receipt.getId().toString(), "amount", allocation.getAmount()));
		}
		receipt.setUnappliedAmount(BigDecimal.ZERO);
		receiptRepository.save(receipt);
		return unwound;
	}

	private ReceiptAllocation apply(Receipt receipt, Invoice invoice, BigDecimal amount) {
		invoice.applyPayment(amount);
		invoiceRepository.save(invoice);
		receipt.setUnappliedAmount(receipt.getUnappliedAmount().subtract(amount));

		ReceiptAllocation allocation = new ReceiptAllocation();
		allocation.setReceiptId(receipt.getId());
		allocation.setInvoiceId(invoice.getId());
		allocation.setAmount(amount);
		allocationRepository.save(allocation);
		events.publishEvent(new MoneyEvents.ReceiptAllocated(allocation.getId()));
		auditService.record("receipt.allocated", "Invoice", invoice.getId(), null,
				Map.of("receiptId", receipt.getId().toString(), "receiptNo", receipt.getReceiptNo(),
						"amount", amount, "invoiceStatus", invoice.getStatus().name()));
		return allocation;
	}
}
