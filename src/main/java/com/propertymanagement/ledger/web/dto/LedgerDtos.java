package com.propertymanagement.ledger.web.dto;

import com.propertymanagement.ledger.domain.AccountType;
import com.propertymanagement.ledger.domain.AccountingPeriodStatus;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalStatus;
import com.propertymanagement.ledger.domain.LedgerAccount;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class LedgerDtos {

	private LedgerDtos() {
	}

	public record AccountResponse(UUID id, String code, String name, AccountType type,
			boolean systemAccount, boolean active) {

		public static AccountResponse from(LedgerAccount account) {
			return new AccountResponse(account.getId(), account.getCode(), account.getName(), account.getType(),
					account.isSystemAccount(), account.isActive());
		}
	}

	public record CreateAccountRequest(
			@NotBlank @Size(max = 20) String code,
			@NotBlank @Size(max = 120) String name,
			@NotNull AccountType type) {
	}

	public record PostingLineRequest(
			@NotBlank String accountCode,
			@DecimalMin("0.00") BigDecimal debit,
			@DecimalMin("0.00") BigDecimal credit,
			@Size(max = 500) String description,
			UUID leaseId) {
	}

	public record ManualJournalRequest(
			@NotNull LocalDate entryDate,
			@Size(max = 500) String memo,
			@NotEmpty List<@Valid PostingLineRequest> lines) {
	}

	public record JournalLineResponse(UUID id, String accountCode, String accountName,
			BigDecimal debit, BigDecimal credit, String description, UUID leaseId) {

		public static JournalLineResponse from(JournalLine line, LedgerAccount account) {
			return new JournalLineResponse(line.getId(), account.getCode(), account.getName(),
					line.getDebit(), line.getCredit(), line.getDescription(), line.getLeaseId());
		}
	}

	public record JournalEntryResponse(UUID id, String entryNo, LocalDate entryDate, String memo,
			String sourceType, UUID sourceId, UUID propertyId, JournalStatus status,
			List<JournalLineResponse> lines) {

		public static JournalEntryResponse from(JournalEntry entry, List<JournalLineResponse> lines) {
			return new JournalEntryResponse(entry.getId(), entry.getEntryNo(), entry.getEntryDate(),
					entry.getMemo(), entry.getSourceType(), entry.getSourceId(), entry.getPropertyId(),
					entry.getStatus(), lines);
		}
	}

	public record TrialBalanceRow(String accountCode, String accountName, AccountType type,
			BigDecimal debit, BigDecimal credit, BigDecimal balance) {
	}

	public record TrialBalanceResponse(LocalDate from, LocalDate to, UUID propertyId,
			List<TrialBalanceRow> rows, BigDecimal totalDebit, BigDecimal totalCredit, boolean balanced) {
	}

	public record StatementRow(String entryNo, LocalDate entryDate, String description,
			BigDecimal debit, BigDecimal credit, BigDecimal balance) {
	}

	public record AccountStatementResponse(String accountCode, String accountName, AccountType type,
			LocalDate from, LocalDate to, BigDecimal openingBalance, BigDecimal closingBalance,
			List<StatementRow> rows) {
	}

	public record CreatePeriodRequest(
			@NotBlank @Size(max = 60) String label,
			@NotNull LocalDate startOn,
			@NotNull LocalDate endOn) {
	}

	public record PeriodResponse(UUID id, String label, LocalDate startOn, LocalDate endOn,
			AccountingPeriodStatus status, UUID closedBy, Instant closedAt) {
	}

	public record ManualPostingResult(JournalEntryResponse entry) {
	}
}
