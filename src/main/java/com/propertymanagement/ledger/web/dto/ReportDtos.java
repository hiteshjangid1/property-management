package com.propertymanagement.ledger.web.dto;

import com.propertymanagement.lease.domain.DepositStatus;
import com.propertymanagement.lease.domain.LeaseStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ReportDtos {

	private ReportDtos() {
	}

	public record RentRollRow(UUID leaseId, String unitLabel, String tenantName, LeaseStatus status,
			LocalDate startOn, LocalDate endOn, BigDecimal monthlyRent, BigDecimal monthlyMaintenance,
			BigDecimal invoiceBalance, BigDecimal creditBalance) {
	}

	public record RentRollResponse(LocalDate asOf, UUID propertyId, List<RentRollRow> rows,
			BigDecimal totalMonthlyRent, BigDecimal totalMonthlyMaintenance, BigDecimal totalInvoiceBalance,
			BigDecimal totalCredit) {
	}

	public record DepositRow(UUID depositId, UUID leaseId, String unitLabel, String tenantName,
			BigDecimal amountHeld, BigDecimal deductions, BigDecimal refundAmount, DepositStatus status,
			LocalDate receivedOn, LocalDate refundedOn, String reference) {
	}

	public record DepositRegisterResponse(LocalDate asOf, UUID propertyId, List<DepositRow> rows,
			BigDecimal totalHeld, BigDecimal totalDeductions, BigDecimal totalRefunded) {
	}

	public record AgingRow(UUID invoiceId, String invoiceNo, UUID leaseId, String unitLabel, String tenantName,
			LocalDate dueOn, long daysOverdue, String bucket, BigDecimal total, BigDecimal paid,
			BigDecimal balance) {
	}

	public record AgingResponse(LocalDate asOf, UUID propertyId, Map<String, BigDecimal> buckets,
			BigDecimal totalOutstanding, List<AgingRow> rows) {
	}

	public record CashBookRow(String entryNo, LocalDate entryDate, String accountCode, String accountName,
			String description, BigDecimal debit, BigDecimal credit, BigDecimal balance) {
	}

	public record CashBookResponse(LocalDate from, LocalDate to, UUID propertyId, BigDecimal openingBalance,
			BigDecimal totalIn, BigDecimal totalOut, BigDecimal closingBalance, List<CashBookRow> rows) {
	}

	public record IncomeLine(String accountCode, String accountName, BigDecimal amount) {
	}

	public record FySummaryResponse(String financialYear, LocalDate from, LocalDate to, UUID propertyId,
			List<IncomeLine> income, BigDecimal totalIncome, Map<String, BigDecimal> receiptsByMethod,
			BigDecimal totalReceipts, BigDecimal depositsReceived, BigDecimal depositsRefunded,
			BigDecimal gstPayable, BigDecimal tdsReceivable, BigDecimal tenantReceivable,
			BigDecimal managementFeeIncome) {
	}

	public record TdsRow(String receiptNo, UUID leaseId, String unitLabel, String tenantName,
			LocalDate receivedOn, BigDecimal amount, String reference) {
	}

	public record TdsRegisterResponse(String financialYear, LocalDate from, LocalDate to, UUID propertyId,
			List<TdsRow> rows, BigDecimal total) {
	}
}
