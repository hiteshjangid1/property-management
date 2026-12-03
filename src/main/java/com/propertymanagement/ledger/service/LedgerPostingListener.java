package com.propertymanagement.ledger.service;

import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceLine;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptAllocation;
import com.propertymanagement.billing.repository.InvoiceLineRepository;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.repository.ReceiptAllocationRepository;
import com.propertymanagement.billing.repository.ReceiptRepository;
import com.propertymanagement.common.events.MoneyEvents;
import com.propertymanagement.ledger.domain.AccountCodes;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Posts every money-moving domain event to the ledger in the same transaction. If a posting
 * fails the business change rolls back with it, so there is never a receipt without a journal.
 */
@Component
public class LedgerPostingListener {

	private final LedgerService ledgerService;
	private final InvoiceRepository invoiceRepository;
	private final InvoiceLineRepository lineRepository;
	private final ReceiptRepository receiptRepository;
	private final ReceiptAllocationRepository allocationRepository;

	public LedgerPostingListener(LedgerService ledgerService, InvoiceRepository invoiceRepository,
			InvoiceLineRepository lineRepository, ReceiptRepository receiptRepository,
			ReceiptAllocationRepository allocationRepository) {
		this.ledgerService = ledgerService;
		this.invoiceRepository = invoiceRepository;
		this.lineRepository = lineRepository;
		this.receiptRepository = receiptRepository;
		this.allocationRepository = allocationRepository;
	}

	@EventListener
	public void invoiceIssued(MoneyEvents.InvoiceIssued event) {
		Invoice invoice = invoiceRepository.findById(event.invoiceId()).orElse(null);
		if (invoice == null) {
			return;
		}
		List<InvoiceLine> lines = lineRepository.findAllByInvoiceIdOrderByCreatedAtAsc(invoice.getId());
		List<LedgerService.PostingLine> postings = new ArrayList<>();
		postings.add(LedgerService.PostingLine.debit(AccountCodes.TENANT_RECEIVABLE, invoice.getTotal(),
				"Invoice " + invoice.getInvoiceNo(), invoice.getPropertyId(), invoice.getLeaseId()));
		BigDecimal credited = BigDecimal.ZERO;
		for (InvoiceLine line : lines) {
			BigDecimal net = line.netAmount();
			if (net.signum() == 0) {
				continue;
			}
			postings.add(LedgerService.PostingLine.credit(PostingRules.incomeAccount(line.getChargeType()), net,
					line.getDescription(), invoice.getPropertyId(), invoice.getLeaseId()));
			credited = credited.add(net);
		}
		addRounding(postings, invoice.getTotal(), credited, invoice.getPropertyId(), invoice.getLeaseId());
		ledgerService.post("INVOICE_ISSUED:" + invoice.getId(), "INVOICE", invoice.getId(), invoice.getIssuedOn(),
				"Invoice " + invoice.getInvoiceNo(), invoice.getPropertyId(), null, postings);
	}

	@EventListener
	public void invoiceLineAdded(MoneyEvents.InvoiceLineAdded event) {
		Invoice invoice = invoiceRepository.findById(event.invoiceId()).orElse(null);
		InvoiceLine line = lineRepository.findById(event.lineId()).orElse(null);
		if (invoice == null || line == null) {
			return;
		}
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(AccountCodes.TENANT_RECEIVABLE, line.netAmount(),
						"Invoice " + invoice.getInvoiceNo() + " - " + line.getDescription(),
						invoice.getPropertyId(), invoice.getLeaseId()),
				LedgerService.PostingLine.credit(PostingRules.incomeAccount(line.getChargeType()), line.netAmount(),
						line.getDescription(), invoice.getPropertyId(), invoice.getLeaseId()));
		ledgerService.post("INVOICE_LINE_ADDED:" + line.getId(), "INVOICE_LINE", line.getId(),
				java.time.LocalDate.now(), "Charge added to invoice " + invoice.getInvoiceNo(),
				invoice.getPropertyId(), null, postings);
	}

	@EventListener
	public void invoiceLineWaived(MoneyEvents.InvoiceLineWaived event) {
		Invoice invoice = invoiceRepository.findById(event.invoiceId()).orElse(null);
		InvoiceLine line = lineRepository.findById(event.lineId()).orElse(null);
		if (invoice == null || line == null || event.amount() == null || event.amount().signum() <= 0) {
			return;
		}
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(PostingRules.incomeAccount(line.getChargeType()), event.amount(),
						"Waiver - " + line.getDescription(), invoice.getPropertyId(), invoice.getLeaseId()),
				LedgerService.PostingLine.credit(AccountCodes.TENANT_RECEIVABLE, event.amount(),
						"Waiver on invoice " + invoice.getInvoiceNo(), invoice.getPropertyId(), invoice.getLeaseId()));
		ledgerService.post("INVOICE_LINE_WAIVED:" + line.getId() + ":"
						+ line.getWaivedAmount().stripTrailingZeros().toPlainString(), "INVOICE_WAIVER",
				invoice.getId(), java.time.LocalDate.now(), "Waiver on invoice " + invoice.getInvoiceNo(),
				invoice.getPropertyId(), null, postings);
	}

	@EventListener
	public void invoiceVoided(MoneyEvents.InvoiceVoided event) {
		Invoice invoice = invoiceRepository.findById(event.invoiceId()).orElse(null);
		if (invoice == null) {
			return;
		}
		List<InvoiceLine> lines = lineRepository.findAllByInvoiceIdOrderByCreatedAtAsc(invoice.getId());
		List<LedgerService.PostingLine> postings = new ArrayList<>();
		postings.add(LedgerService.PostingLine.credit(AccountCodes.TENANT_RECEIVABLE, invoice.getTotal(),
				"Void invoice " + invoice.getInvoiceNo(), invoice.getPropertyId(), invoice.getLeaseId()));
		BigDecimal debited = BigDecimal.ZERO;
		for (InvoiceLine line : lines) {
			BigDecimal net = line.netAmount();
			if (net.signum() == 0) {
				continue;
			}
			postings.add(LedgerService.PostingLine.debit(PostingRules.incomeAccount(line.getChargeType()), net,
					"Void - " + line.getDescription(), invoice.getPropertyId(), invoice.getLeaseId()));
			debited = debited.add(net);
		}
		addRoundingReversed(postings, invoice.getTotal(), debited, invoice.getPropertyId(), invoice.getLeaseId());
		ledgerService.post("INVOICE_VOIDED:" + invoice.getId(), "INVOICE_VOID", invoice.getId(),
				java.time.LocalDate.now(), "Void invoice " + invoice.getInvoiceNo(), invoice.getPropertyId(),
				null, postings);
	}

	@EventListener
	public void receiptRecorded(MoneyEvents.ReceiptRecorded event) {
		Receipt receipt = receiptRepository.findById(event.receiptId()).orElse(null);
		if (receipt == null) {
			return;
		}
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(PostingRules.receiptAccount(receipt.getMethod()), receipt.getAmount(),
						"Receipt " + receipt.getReceiptNo() + " via " + receipt.getMethod().name(),
						receipt.getPropertyId(), receipt.getLeaseId()),
				LedgerService.PostingLine.credit(AccountCodes.TENANT_CREDIT, receipt.getAmount(),
						"Unapplied receipt " + receipt.getReceiptNo(), receipt.getPropertyId(), receipt.getLeaseId()));
		ledgerService.post("RECEIPT_RECORDED:" + receipt.getId(), "RECEIPT", receipt.getId(), receipt.getReceivedOn(),
				"Receipt " + receipt.getReceiptNo(), receipt.getPropertyId(), receipt.getRecordedBy(), postings);
	}

	@EventListener
	public void receiptAllocated(MoneyEvents.ReceiptAllocated event) {
		ReceiptAllocation allocation = allocationRepository.findById(event.allocationId()).orElse(null);
		if (allocation == null) {
			return;
		}
		Receipt receipt = receiptRepository.findById(allocation.getReceiptId()).orElse(null);
		if (receipt == null) {
			return;
		}
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(AccountCodes.TENANT_CREDIT, allocation.getAmount(),
						"Apply receipt " + receipt.getReceiptNo(), receipt.getPropertyId(), receipt.getLeaseId()),
				LedgerService.PostingLine.credit(AccountCodes.TENANT_RECEIVABLE, allocation.getAmount(),
						"Allocate receipt " + receipt.getReceiptNo(), receipt.getPropertyId(), receipt.getLeaseId()));
		ledgerService.post("RECEIPT_ALLOCATED:" + allocation.getId(), "RECEIPT_ALLOCATION", allocation.getId(),
				receipt.getReceivedOn(), "Allocate " + receipt.getReceiptNo(), receipt.getPropertyId(),
				receipt.getRecordedBy(), postings);
	}

	@EventListener
	public void allocationReversed(MoneyEvents.AllocationReversed event) {
		ReceiptAllocation allocation = allocationRepository.findById(event.allocationId()).orElse(null);
		if (allocation == null) {
			return;
		}
		Receipt receipt = receiptRepository.findById(allocation.getReceiptId()).orElse(null);
		if (receipt == null) {
			return;
		}
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(AccountCodes.TENANT_RECEIVABLE, allocation.getAmount(),
						"Reverse allocation " + receipt.getReceiptNo(), receipt.getPropertyId(),
						receipt.getLeaseId()),
				LedgerService.PostingLine.credit(AccountCodes.TENANT_CREDIT, allocation.getAmount(),
						"Restore credit " + receipt.getReceiptNo(), receipt.getPropertyId(), receipt.getLeaseId()));
		ledgerService.post("ALLOCATION_REVERSED:" + allocation.getId(), "ALLOCATION_REVERSAL", allocation.getId(),
				receipt.getReversedAt() == null ? receipt.getReceivedOn()
						: receipt.getReversedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
				"Reverse allocation " + receipt.getReceiptNo(), receipt.getPropertyId(), null, postings);
	}

	@EventListener
	public void receiptReversed(MoneyEvents.ReceiptReversed event) {
		Receipt receipt = receiptRepository.findById(event.receiptId()).orElse(null);
		if (receipt == null) {
			return;
		}
		java.time.LocalDate date = receipt.getReversedAt() == null ? receipt.getReceivedOn()
				: receipt.getReversedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(AccountCodes.TENANT_CREDIT, receipt.getAmount(),
						"Reverse receipt " + receipt.getReceiptNo(), receipt.getPropertyId(), receipt.getLeaseId()),
				LedgerService.PostingLine.credit(PostingRules.receiptAccount(receipt.getMethod()),
						receipt.getAmount(), "Reverse receipt " + receipt.getReceiptNo(), receipt.getPropertyId(),
						receipt.getLeaseId()));
		ledgerService.post("RECEIPT_REVERSED:" + receipt.getId(), "RECEIPT_REVERSAL", receipt.getId(), date,
				"Reverse receipt " + receipt.getReceiptNo(), receipt.getPropertyId(), null, postings);
	}

	@EventListener
	public void depositReceived(MoneyEvents.DepositReceived event) {
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(AccountCodes.DEPOSIT_BANK, event.amount(),
						"Security deposit received", event.propertyId(), event.leaseId()),
				LedgerService.PostingLine.credit(AccountCodes.DEPOSIT_LIABILITY, event.amount(),
						"Security deposit held", event.propertyId(), event.leaseId()));
		ledgerService.post("DEPOSIT_RECEIVED:" + event.depositId(), "DEPOSIT", event.depositId(), event.on(),
				"Security deposit received", event.propertyId(), null, postings);
	}

	@EventListener
	public void depositRefunded(MoneyEvents.DepositRefunded event) {
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(AccountCodes.DEPOSIT_LIABILITY, event.amount(),
						"Security deposit refunded", event.propertyId(), event.leaseId()),
				LedgerService.PostingLine.credit(AccountCodes.DEPOSIT_BANK, event.amount(),
						"Security deposit refund paid", event.propertyId(), event.leaseId()));
		ledgerService.post("DEPOSIT_REFUNDED:" + event.depositId() + ":" + event.amount().stripTrailingZeros()
						.toPlainString(), "DEPOSIT_REFUND", event.depositId(), event.on(),
				"Security deposit refunded", event.propertyId(), null, postings);
	}

	@EventListener
	public void depositCarriedOver(MoneyEvents.DepositCarriedOver event) {
		List<LedgerService.PostingLine> postings = List.of(
				LedgerService.PostingLine.debit(AccountCodes.DEPOSIT_LIABILITY, event.amount(),
						"Deposit carried from previous lease", event.propertyId(), event.fromLeaseId()),
				LedgerService.PostingLine.credit(AccountCodes.DEPOSIT_LIABILITY, event.amount(),
						"Deposit carried to successor lease", event.propertyId(), event.toLeaseId()));
		ledgerService.post("DEPOSIT_CARRIED:" + event.depositId() + ":" + event.toLeaseId(), "DEPOSIT_CARRY",
				event.depositId(), event.on(), "Deposit carried over", event.propertyId(), null, postings);
	}

	private void addRounding(List<LedgerService.PostingLine> postings, BigDecimal total, BigDecimal credited,
			UUID propertyId, UUID leaseId) {
		BigDecimal difference = total.subtract(credited);
		if (difference.signum() > 0) {
			postings.add(LedgerService.PostingLine.credit(AccountCodes.OTHER_INCOME, difference,
					"Invoice rounding", propertyId, leaseId));
		} else if (difference.signum() < 0) {
			postings.add(LedgerService.PostingLine.debit(AccountCodes.OTHER_INCOME, difference.negate(),
					"Invoice rounding", propertyId, leaseId));
		}
	}

	private void addRoundingReversed(List<LedgerService.PostingLine> postings, BigDecimal total, BigDecimal debited,
			UUID propertyId, UUID leaseId) {
		BigDecimal difference = total.subtract(debited);
		if (difference.signum() > 0) {
			postings.add(LedgerService.PostingLine.debit(AccountCodes.OTHER_INCOME, difference,
					"Invoice rounding", propertyId, leaseId));
		} else if (difference.signum() < 0) {
			postings.add(LedgerService.PostingLine.credit(AccountCodes.OTHER_INCOME, difference.negate(),
					"Invoice rounding", propertyId, leaseId));
		}
	}
}
