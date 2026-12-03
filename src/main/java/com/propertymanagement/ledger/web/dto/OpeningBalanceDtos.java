package com.propertymanagement.ledger.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class OpeningBalanceDtos {

	private OpeningBalanceDtos() {
	}

	public record Row(int line, String accountCode, String accountName, BigDecimal debit,
			BigDecimal credit, String description, boolean valid, List<String> errors) {
	}

	public record PreviewResponse(UUID propertyId, LocalDate asOn, int totalRows, int validRows,
			BigDecimal totalDebit, BigDecimal totalCredit, boolean balanced, List<Row> rows) {
	}

	public record ImportResponse(UUID id, UUID propertyId, LocalDate asOn, int rowCount,
			BigDecimal totalDebit, BigDecimal totalCredit, UUID journalEntryId, Instant createdAt) {
	}
}
