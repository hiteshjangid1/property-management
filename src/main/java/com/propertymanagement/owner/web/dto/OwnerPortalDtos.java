package com.propertymanagement.owner.web.dto;

import com.propertymanagement.ledger.web.dto.LedgerDtos;
import com.propertymanagement.ledger.web.dto.ManagementFeeDtos;
import com.propertymanagement.owner.domain.ExpenseApproval;
import com.propertymanagement.owner.domain.ExpenseApprovalStatus;
import com.propertymanagement.owner.domain.OwnerPayout;
import com.propertymanagement.owner.domain.OwnerStatement;
import com.propertymanagement.owner.domain.PayoutMethod;
import com.propertymanagement.owner.domain.PayoutStatus;
import com.propertymanagement.owner.domain.StatementLine;
import com.propertymanagement.owner.domain.StatementLineType;
import com.propertymanagement.owner.domain.StatementStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class OwnerPortalDtos {

	private OwnerPortalDtos() {
	}

	// ---- Invitations ---------------------------------------------------

	public record InviteResponse(UUID ownerId, UUID userId, String invitationToken) {
	}

	// ---- Portfolio -----------------------------------------------------

	public record PortfolioResponse(UUID ownerId, String ownerName, LocalDate asOf,
			List<PortfolioProperty> properties, BigDecimal monthIncome, BigDecimal monthExpenses,
			BigDecimal openReceivable, int pendingApprovals, int openStatements) {
	}

	public record PortfolioProperty(UUID propertyId, String propertyName, String city, BigDecimal sharePct,
			int unitsOwned, int occupiedUnits, BigDecimal monthIncome, BigDecimal monthExpenses,
			BigDecimal openReceivable, int pendingApprovals) {
	}

	// ---- Statements ----------------------------------------------------

	public record GenerateStatementRequest(@NotBlank String period) {
	}

	public record StatementSummary(UUID id, UUID ownerId, UUID propertyId, String propertyName,
			LocalDate periodStart, LocalDate periodEnd, String fyLabel, BigDecimal grossIncome,
			BigDecimal expenses, BigDecimal managementFee, BigDecimal gstOnFee, BigDecimal tdsCredit,
			BigDecimal netToOwner, StatementStatus status, Instant generatedAt, Instant publishedAt) {

		public static StatementSummary from(OwnerStatement statement, String propertyName) {
			return new StatementSummary(statement.getId(), statement.getOwnerId(), statement.getPropertyId(),
					propertyName, statement.getPeriodStart(), statement.getPeriodEnd(), statement.getFyLabel(),
					statement.getGrossIncome(), statement.getExpenses(), statement.getManagementFee(),
					statement.getGstOnFee(), statement.getTdsCredit(), statement.getNetToOwner(),
					statement.getStatus(), statement.getGeneratedAt(), statement.getPublishedAt());
		}
	}

	public record StatementDetail(StatementSummary statement, List<StatementLineResponse> lines) {
	}

	public record StatementLineResponse(UUID id, StatementLineType lineType, String category, String description,
			BigDecimal amount, LocalDate lineDate, String sourceType, UUID sourceId, UUID entryId) {

		public static StatementLineResponse from(StatementLine line) {
			return new StatementLineResponse(line.getId(), line.getLineType(), line.getCategory(),
					line.getDescription(), line.getAmount(), line.getLineDate(), line.getSourceType(),
					line.getSourceId(), line.getEntryId());
		}
	}

	public record ReceiptSource(UUID id, String receiptNo, String method, BigDecimal amount, LocalDate receivedOn,
			String reference, String status) {
	}

	public record WorkOrderSource(UUID id, String workOrderNo, String title, String status, BigDecimal labourCost,
			BigDecimal materialsCost, String vendorName) {
	}

	public record LineSourceResponse(StatementLineResponse line, LedgerDtos.JournalEntryResponse journalEntry,
			ManagementFeeDtos.Response managementFee, ReceiptSource receipt, WorkOrderSource workOrder) {
	}

	// ---- Payouts -------------------------------------------------------

	public record PayoutRequest(
			@NotNull @DecimalMin(value = "0.01") BigDecimal amount,
			@NotNull PayoutMethod method,
			@Size(max = 100) String reference,
			LocalDate scheduledFor,
			LocalDate paidOn,
			UUID statementId) {
	}

	public record PayPayoutRequest(@Size(max = 100) String reference, LocalDate paidOn) {
	}

	public record PayoutResponse(UUID id, UUID ownerId, UUID propertyId, UUID statementId, String payoutNo,
			BigDecimal amount, PayoutMethod method, String reference, PayoutStatus status,
			LocalDate scheduledFor, LocalDate paidOn, UUID journalEntryId, Instant createdAt) {

		public static PayoutResponse from(OwnerPayout payout) {
			return new PayoutResponse(payout.getId(), payout.getOwnerId(), payout.getPropertyId(),
					payout.getStatementId(), payout.getPayoutNo(), payout.getAmount(), payout.getMethod(),
					payout.getReference(), payout.getStatus(), payout.getScheduledFor(), payout.getPaidOn(),
					payout.getJournalEntryId(), payout.getCreatedAt());
		}
	}

	// ---- Expense approvals ---------------------------------------------

	public record DecisionRequest(@Size(max = 1000) String note) {
	}

	public record ExpenseApprovalResponse(UUID id, UUID propertyId, UUID ownerId, UUID workOrderId,
			String workOrderNo, String title, BigDecimal amount, ExpenseApprovalStatus status,
			Instant requestedAt, Instant decidedAt, UUID decidedBy, String note, UUID journalEntryId) {

		public static ExpenseApprovalResponse from(ExpenseApproval approval, String workOrderNo, String title) {
			return new ExpenseApprovalResponse(approval.getId(), approval.getPropertyId(),
					approval.getOwnerId(), approval.getWorkOrderId(), workOrderNo, title, approval.getAmount(),
					approval.getStatus(), approval.getRequestedAt(), approval.getDecidedAt(),
					approval.getDecidedBy(), approval.getNote(), approval.getJournalEntryId());
		}
	}

	// ---- Year-end pack -------------------------------------------------

	public record CategoryAmount(String category, BigDecimal amount) {
	}

	public record DocumentSummary(UUID id, String classification, String fileName, Instant createdAt) {
	}

	public record PropertyYearEnd(UUID propertyId, String propertyName, BigDecimal grossIncome,
			BigDecimal expenses, BigDecimal managementFee, BigDecimal gstOnFee, BigDecimal tdsCredit,
			BigDecimal netToOwner) {
	}

	public record YearEndResponse(String fy, LocalDate from, LocalDate to, UUID ownerId, String ownerName,
			List<PropertyYearEnd> properties, List<StatementSummary> statements,
			List<CategoryAmount> income, List<CategoryAmount> expenses, BigDecimal tdsCredit,
			List<PayoutResponse> payouts, List<DocumentSummary> documents) {
	}
}
