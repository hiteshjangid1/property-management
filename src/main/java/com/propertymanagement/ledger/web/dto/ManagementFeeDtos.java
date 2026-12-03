package com.propertymanagement.ledger.web.dto;

import com.propertymanagement.ledger.domain.ManagementFeeInvoice;
import com.propertymanagement.ledger.domain.ManagementFeeStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class ManagementFeeDtos {

	private ManagementFeeDtos() {
	}

	public record IssueRequest(
			@NotBlank @Size(max = 7) String period,
			UUID ownerId,
			LocalDate dueOn) {
	}

	public record PayRequest(
			@NotNull LocalDate paidOn,
			@DecimalMin("0.00") BigDecimal tdsAmount,
			@Size(max = 100) String reference) {
	}

	public record Response(UUID id, String invoiceNo, UUID propertyId, UUID ownerId, String ownerName,
			String period, BigDecimal baseFee, BigDecimal gstRate, BigDecimal gstAmount, BigDecimal total,
			BigDecimal tdsAmount, BigDecimal paidAmount, BigDecimal balance, ManagementFeeStatus status,
			LocalDate issuedOn, LocalDate dueOn, LocalDate paidOn, String reference, UUID journalEntryId) {

		public static Response from(ManagementFeeInvoice invoice, String ownerName) {
			return new Response(invoice.getId(), invoice.getInvoiceNo(), invoice.getPropertyId(),
					invoice.getOwnerId(), ownerName, invoice.getPeriodLabel(), invoice.getBaseFee(),
					invoice.getGstRate(), invoice.getGstAmount(), invoice.getTotal(), invoice.getTdsAmount(),
					invoice.getPaidAmount(), invoice.balance(), invoice.getStatus(), invoice.getIssuedOn(),
					invoice.getDueOn(), invoice.getPaidOn(), invoice.getReference(), invoice.getJournalEntryId());
		}
	}
}
