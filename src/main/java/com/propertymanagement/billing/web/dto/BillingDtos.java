package com.propertymanagement.billing.web.dto;

import com.propertymanagement.billing.domain.ChargeType;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceKind;
import com.propertymanagement.billing.domain.InvoiceLine;
import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.domain.PaymentMethod;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptAllocation;
import com.propertymanagement.billing.domain.ReceiptStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class BillingDtos {

	private BillingDtos() {
	}

	// ---- Rent run ------------------------------------------------------

	public record RentRunRequest(
			@NotBlank @Pattern(regexp = "\\d{4}-\\d{2}", message = "must be YYYY-MM") String period) {
	}

	public record RentRunResponse(String period, int created, int skipped, List<InvoiceResponse> invoices) {
	}

	public record LateFeeRunResponse(LocalDate asOf, int applied, List<InvoiceResponse> invoices) {
	}

	// ---- Invoices ------------------------------------------------------

	public record ChargeRequest(
			@NotNull ChargeType chargeType,
			@Size(max = 500) String description,
			@NotNull @DecimalMin("0.01") BigDecimal amount) {
	}

	public record AdhocInvoiceRequest(
			LocalDate dueOn,
			@NotEmpty List<@Valid ChargeRequest> lines) {
	}

	public record WaiveRequest(
			@NotNull @DecimalMin("0.01") BigDecimal amount,
			@NotBlank @Size(max = 500) String reason) {
	}

	public record VoidRequest(@NotBlank @Size(max = 500) String reason) {
	}

	public record InvoiceResponse(UUID id, UUID propertyId, UUID leaseId, UUID unitId, String invoiceNo,
			InvoiceKind kind, LocalDate periodStart, LocalDate periodEnd, LocalDate issuedOn, LocalDate dueOn,
			InvoiceStatus status, BigDecimal total, BigDecimal amountPaid, BigDecimal balance,
			String voidReason, Instant createdAt) {

		public static InvoiceResponse from(Invoice invoice) {
			return new InvoiceResponse(invoice.getId(), invoice.getPropertyId(), invoice.getLeaseId(),
					invoice.getUnitId(), invoice.getInvoiceNo(), invoice.getKind(), invoice.getPeriodStart(),
					invoice.getPeriodEnd(), invoice.getIssuedOn(), invoice.getDueOn(), invoice.getStatus(),
					invoice.getTotal(), invoice.getAmountPaid(), invoice.balance(), invoice.getVoidReason(),
					invoice.getCreatedAt());
		}
	}

	public record LineResponse(UUID id, ChargeType chargeType, String description, BigDecimal amount,
			BigDecimal waivedAmount, BigDecimal netAmount, String waiverReason, UUID waivedBy) {

		public static LineResponse from(InvoiceLine line) {
			return new LineResponse(line.getId(), line.getChargeType(), line.getDescription(), line.getAmount(),
					line.getWaivedAmount(), line.netAmount(), line.getWaiverReason(), line.getWaivedBy());
		}
	}

	public record AllocationResponse(UUID id, UUID receiptId, UUID invoiceId, BigDecimal amount,
			boolean reversed, Instant createdAt) {

		public static AllocationResponse from(ReceiptAllocation allocation) {
			return new AllocationResponse(allocation.getId(), allocation.getReceiptId(),
					allocation.getInvoiceId(), allocation.getAmount(), allocation.isReversed(),
					allocation.getCreatedAt());
		}
	}

	public record InvoiceDetailResponse(InvoiceResponse invoice, List<LineResponse> lines,
			List<AllocationResponse> allocations) {
	}

	// ---- Receipts ------------------------------------------------------

	public record AllocationRequest(@NotNull UUID invoiceId, @NotNull @DecimalMin("0.01") BigDecimal amount) {
	}

	public record ReceiptRequest(
			@NotNull PaymentMethod method,
			@NotNull @DecimalMin("0.01") BigDecimal amount,
			@NotNull LocalDate receivedOn,
			@Size(max = 100) String reference,
			@Size(max = 100) String idempotencyKey,
			List<@Valid AllocationRequest> allocations) {
	}

	public record BounceRequest(
			@NotBlank @Size(max = 500) String reason,
			@DecimalMin("0") BigDecimal bounceFee) {
	}

	public record ReverseRequest(@NotBlank @Size(max = 500) String reason) {
	}

	public record ReceiptResponse(UUID id, UUID propertyId, UUID leaseId, String receiptNo,
			PaymentMethod method, ReceiptStatus status, BigDecimal amount, BigDecimal unappliedAmount,
			LocalDate receivedOn, String reference, String gatewayReference, UUID proofDocumentId,
			String reversalReason, Instant reversedAt, Instant createdAt) {

		public static ReceiptResponse from(Receipt receipt) {
			return new ReceiptResponse(receipt.getId(), receipt.getPropertyId(), receipt.getLeaseId(),
					receipt.getReceiptNo(), receipt.getMethod(), receipt.getStatus(), receipt.getAmount(),
					receipt.getUnappliedAmount(), receipt.getReceivedOn(), receipt.getReference(),
					receipt.getGatewayReference(), receipt.getProofDocumentId(), receipt.getReversalReason(),
					receipt.getReversedAt(), receipt.getCreatedAt());
		}
	}

	public record ReceiptDetailResponse(ReceiptResponse receipt, List<AllocationResponse> allocations) {
	}

	// ---- Dues, delinquency, tenant ------------------------------------

	public record DuesResponse(UUID leaseId, BigDecimal totalDue, BigDecimal overdue, BigDecimal credit,
			List<InvoiceResponse> openInvoices) {
	}

	public record DelinquencyRow(UUID leaseId, UUID unitId, String unitLabel, String primaryTenant,
			BigDecimal outstanding, Map<String, BigDecimal> buckets, LocalDate oldestDueOn, BigDecimal credit) {
	}

	public record DelinquencyResponse(LocalDate asOf, BigDecimal totalOutstanding,
			Map<String, BigDecimal> buckets, List<DelinquencyRow> rows) {
	}

	public record TenantPaymentRequest(
			@NotNull @DecimalMin("0.01") BigDecimal amount,
			UUID invoiceId,
			@Size(max = 100) String idempotencyKey,
			Boolean simulateFailure) {
	}

	// ---- Deposit disposition -----------------------------------------

	public record DeductionRequest(
			@NotNull com.propertymanagement.lease.domain.DeductionCategory category,
			@Size(max = 500) String description,
			@NotNull @DecimalMin("0.01") BigDecimal amount) {
	}

	public record DispositionRequest(List<@Valid DeductionRequest> deductions) {
	}

	public record DeductionResponse(UUID id, com.propertymanagement.lease.domain.DeductionCategory category,
			String description, BigDecimal amount, UUID invoiceId) {
	}

	public record DispositionResponse(com.propertymanagement.lease.web.dto.LeaseDtos.DepositResponse deposit,
			List<DeductionResponse> deductions, UUID chargeInvoiceId, UUID adjustmentReceiptId) {
	}

	// ---- Matching suggestions ----------------------------------------

	public record MatchSuggestion(InvoiceResponse invoice, BigDecimal suggestedAmount, int score, String reason) {
	}

	public record RentSummaryResponse(UUID leaseId, String financialYear, LocalDate from, LocalDate to,
			BigDecimal rentBilled, BigDecimal totalPaid, List<ReceiptResponse> receipts) {
	}
}
