package com.propertymanagement.vendor.web.dto;

import com.propertymanagement.maintenance.domain.WorkOrderCategory;
import com.propertymanagement.vendor.domain.Asset;
import com.propertymanagement.vendor.domain.MaintenanceSchedule;
import com.propertymanagement.vendor.domain.QuoteStatus;
import com.propertymanagement.vendor.domain.Vendor;
import com.propertymanagement.vendor.domain.VendorCategory;
import com.propertymanagement.vendor.domain.VendorInvoice;
import com.propertymanagement.vendor.domain.VendorInvoiceStatus;
import com.propertymanagement.vendor.domain.VendorKycStatus;
import com.propertymanagement.vendor.domain.VendorQuote;
import com.propertymanagement.vendor.domain.VendorStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class VendorDtos {

	private VendorDtos() {
	}

	// ---- Vendors -------------------------------------------------------

	public record CreateVendorRequest(
			@NotBlank @Size(max = 255) String legalName,
			@Size(max = 255) String contactName,
			@Size(max = 20) String phone,
			@Email @Size(max = 255) String email,
			@NotNull VendorCategory category,
			@Size(max = 10) String pan,
			@Size(max = 15) String gstin,
			LocalDate insuranceExpiry,
			Integer rating,
			@Size(max = 2000) String notes) {
	}

	public record UpdateVendorRequest(
			@NotBlank @Size(max = 255) String legalName,
			@Size(max = 255) String contactName,
			@Size(max = 20) String phone,
			@Email @Size(max = 255) String email,
			@NotNull VendorCategory category,
			@Size(max = 10) String pan,
			@Size(max = 15) String gstin,
			LocalDate insuranceExpiry,
			Integer rating,
			@Size(max = 2000) String notes,
			VendorStatus status) {
	}

	public record KycRequest(@NotNull VendorKycStatus kycStatus, @Size(max = 1000) String note) {
	}

	public record VendorResponse(UUID id, UUID propertyId, String legalName, String contactName, String phone,
			String email, VendorCategory category, String pan, String gstin, VendorKycStatus kycStatus,
			LocalDate insuranceExpiry, VendorStatus status, Integer rating, String notes, UUID userId,
			Instant createdAt, Instant updatedAt) {

		public static VendorResponse from(Vendor vendor) {
			return new VendorResponse(vendor.getId(), vendor.getPropertyId(), vendor.getLegalName(),
					vendor.getContactName(), vendor.getPhone(), vendor.getEmail(), vendor.getCategory(),
					vendor.getPan(), vendor.getGstin(), vendor.getKycStatus(), vendor.getInsuranceExpiry(),
					vendor.getStatus(), vendor.getRating(), vendor.getNotes(), vendor.getUserId(),
					vendor.getCreatedAt(), vendor.getUpdatedAt());
		}
	}

	public record InviteResponse(UUID vendorId, UUID userId, String invitationToken) {
	}

	public record VendorPortfolioResponse(VendorResponse vendor, int openWorkOrders, int pendingQuotes,
			int unpaidInvoices) {
	}

	// ---- Quotes --------------------------------------------------------

	public record RequestQuoteRequest(@NotNull UUID vendorId, @Size(max = 2000) String scope) {
	}

	public record SubmitQuoteRequest(
			@NotNull @DecimalMin("0") BigDecimal amount,
			@Size(max = 2000) String scope,
			@Size(max = 1000) String note) {
	}

	public record QuoteDecisionRequest(@Size(max = 1000) String note) {
	}

	public record QuoteResponse(UUID id, UUID workOrderId, UUID vendorId, String vendorName, BigDecimal amount,
			String scope, QuoteStatus status, String note, Instant submittedAt, Instant decidedAt,
			Instant createdAt) {

		public static QuoteResponse from(VendorQuote quote, String vendorName) {
			return new QuoteResponse(quote.getId(), quote.getWorkOrderId(), quote.getVendorId(), vendorName,
					quote.getAmount(), quote.getScope(), quote.getStatus(), quote.getNote(),
					quote.getSubmittedAt(), quote.getDecidedAt(), quote.getCreatedAt());
		}
	}

	// ---- Invoices and payables ----------------------------------------

	public record CreateInvoiceRequest(
			@NotBlank @Size(max = 60) String invoiceNo,
			@NotNull @DecimalMin("0") BigDecimal amount,
			@DecimalMin("0") BigDecimal gstAmount,
			@DecimalMin("0") BigDecimal tdsAmount,
			@NotNull LocalDate invoiceDate,
			LocalDate dueOn,
			UUID workOrderId) {
	}

	public record PayInvoiceRequest(
			@NotNull LocalDate paidOn,
			@Size(max = 30) String method,
			@Size(max = 100) String reference) {
	}

	public record InvoiceResponse(UUID id, UUID vendorId, String vendorName, UUID propertyId, UUID workOrderId,
			String invoiceNo, BigDecimal amount, BigDecimal gstAmount, BigDecimal tdsAmount,
			BigDecimal payableAmount, VendorInvoiceStatus status, LocalDate invoiceDate, LocalDate dueOn,
			LocalDate paidOn, UUID journalEntryId, Instant createdAt) {

		public static InvoiceResponse from(VendorInvoice invoice, String vendorName) {
			return new InvoiceResponse(invoice.getId(), invoice.getVendorId(), vendorName,
					invoice.getPropertyId(), invoice.getWorkOrderId(), invoice.getInvoiceNo(),
					invoice.getAmount(), invoice.getGstAmount(), invoice.getTdsAmount(),
					invoice.payableAmount(), invoice.getStatus(), invoice.getInvoiceDate(),
					invoice.getDueOn(), invoice.getPaidOn(), invoice.getJournalEntryId(),
					invoice.getCreatedAt());
		}
	}

	public record PayableAgingRow(UUID vendorId, String vendorName, BigDecimal current, BigDecimal days1To30,
			BigDecimal days31To60, BigDecimal days61To90, BigDecimal days90Plus, BigDecimal total) {
	}

	public record PayableAgingResponse(LocalDate asOf, List<PayableAgingRow> rows, BigDecimal total) {
	}

	// ---- Work-order attachments ---------------------------------------

	public record AttachmentResponse(UUID id, UUID documentId, String fileName, String mimeType, long sizeBytes,
			Instant createdAt) {
	}

	// ---- Assets and preventive maintenance ----------------------------

	public record AssetRequest(
			@NotBlank @Size(max = 200) String name,
			@NotBlank @Size(max = 40) String category,
			UUID unitId,
			LocalDate installedOn,
			LocalDate warrantyUntil,
			@Size(max = 2000) String notes) {
	}

	public record AssetResponse(UUID id, UUID propertyId, UUID unitId, String name, String category,
			LocalDate installedOn, LocalDate warrantyUntil, String notes, Instant createdAt) {

		public static AssetResponse from(Asset asset) {
			return new AssetResponse(asset.getId(), asset.getPropertyId(), asset.getUnitId(), asset.getName(),
					asset.getCategory(), asset.getInstalledOn(), asset.getWarrantyUntil(), asset.getNotes(),
					asset.getCreatedAt());
		}
	}

	public record ScheduleRequest(
			@NotBlank @Size(max = 200) String title,
			@NotNull WorkOrderCategory category,
			@Min(1) int cadenceDays,
			@NotNull LocalDate nextDueOn,
			UUID unitId,
			UUID assetId) {
	}

	public record ScheduleResponse(UUID id, UUID propertyId, UUID unitId, UUID assetId, String title,
			WorkOrderCategory category, int cadenceDays, LocalDate nextDueOn, LocalDate lastCompletedOn,
			LocalDate lastGeneratedOn, boolean active, Instant createdAt) {

		public static ScheduleResponse from(MaintenanceSchedule schedule) {
			return new ScheduleResponse(schedule.getId(), schedule.getPropertyId(), schedule.getUnitId(),
					schedule.getAssetId(), schedule.getTitle(), schedule.getCategory(),
					schedule.getCadenceDays(), schedule.getNextDueOn(), schedule.getLastCompletedOn(),
					schedule.getLastGeneratedOn(), schedule.isActive(), schedule.getCreatedAt());
		}
	}

	public record GenerateDueResponse(int generated, List<UUID> workOrderIds) {
	}

	public record UnitHistoryResponse(UUID unitId, List<UUID> workOrderIds, BigDecimal totalCost) {
	}
}
