package com.propertymanagement.ledger.web.dto;

import com.propertymanagement.ledger.domain.BankTransaction;
import com.propertymanagement.ledger.domain.BankTransactionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class BankDtos {

	private BankDtos() {
	}

	public record TransactionRequest(
			@NotNull LocalDate valueDate,
			@NotBlank @Size(max = 500) String description,
			@NotNull BigDecimal amount,
			@Size(max = 100) String reference,
			@Size(max = 20) String accountCode) {
	}

	public record ImportRequest(@NotEmpty List<@Valid TransactionRequest> transactions) {
	}

	public record TransactionResponse(UUID id, String accountCode, LocalDate valueDate, String description,
			BigDecimal amount, String reference, BankTransactionStatus status, UUID matchedLineId) {

		public static TransactionResponse from(BankTransaction transaction) {
			return new TransactionResponse(transaction.getId(), transaction.getAccountCode(),
					transaction.getValueDate(), transaction.getDescription(), transaction.getAmount(),
					transaction.getReference(), transaction.getStatus(), transaction.getMatchedLineId());
		}
	}

	public record MatchRequest(@NotNull UUID journalLineId) {
	}

	public record AutoMatchResponse(int matched, int remaining) {
	}

	public record ReconciliationSummary(UUID propertyId, String accountCode, long matchedCount,
			long unmatchedCount, BigDecimal statementBalance, BigDecimal ledgerBalance, BigDecimal difference) {
	}

	public record DepositReconciliation(UUID propertyId, BigDecimal liabilityBalance, BigDecimal registerBalance,
			BigDecimal depositBankBalance, BigDecimal liabilityVsRegister, BigDecimal liabilityVsBank) {
	}
}
