package com.propertymanagement.common.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Money-moving domain events. They are published synchronously inside the transaction that
 * caused them, so the ledger posts in the same unit of work and a failed posting rolls the
 * business change back.
 */
public final class MoneyEvents {

	private MoneyEvents() {
	}

	public record InvoiceIssued(UUID invoiceId) {
	}

	public record InvoiceLineAdded(UUID invoiceId, UUID lineId) {
	}

	public record InvoiceLineWaived(UUID invoiceId, UUID lineId, BigDecimal amount) {
	}

	public record InvoiceVoided(UUID invoiceId) {
	}

	public record ReceiptRecorded(UUID receiptId) {
	}

	public record ReceiptAllocated(UUID allocationId) {
	}

	public record AllocationReversed(UUID allocationId) {
	}

	public record ReceiptReversed(UUID receiptId) {
	}

	public record DepositReceived(UUID depositId, UUID leaseId, UUID propertyId, UUID unitId, BigDecimal amount,
			LocalDate on) {
	}

	public record DepositRefunded(UUID depositId, UUID leaseId, UUID propertyId, UUID unitId, BigDecimal amount,
			LocalDate on) {
	}

	public record DepositCarriedOver(UUID depositId, UUID fromLeaseId, UUID toLeaseId, UUID propertyId,
			UUID unitId, BigDecimal amount, LocalDate on) {
	}
}
