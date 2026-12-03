package com.propertymanagement.lease.web.dto;

import com.propertymanagement.lease.domain.AmendmentKind;
import com.propertymanagement.lease.domain.LeaseAmendment;
import com.propertymanagement.lease.domain.RenewalOffer;
import com.propertymanagement.lease.domain.RenewalStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class LifecycleDtos {

	private LifecycleDtos() {
	}

	public record AmendmentRequest(
			@NotNull LocalDate effectiveOn,
			@DecimalMin("0.01") BigDecimal rentAmount,
			@DecimalMin("0") BigDecimal maintenanceCharge,
			LocalDate endOn,
			@Min(1) @Max(28) Integer dueDay,
			@Min(0) @Max(180) Integer noticeDays,
			@NotBlank @Size(max = 500) String reason) {
	}

	public record AmendmentResponse(UUID id, UUID leaseId, LocalDate effectiveOn, AmendmentKind kind,
			BigDecimal rentAmount, BigDecimal maintenanceCharge, LocalDate endOn, Integer dueDay, Integer noticeDays,
			String reason, String changes, UUID approvedBy, Instant createdAt) {

		public static AmendmentResponse from(LeaseAmendment a) {
			return new AmendmentResponse(a.getId(), a.getLeaseId(), a.getEffectiveOn(), a.getKind(), a.getRentAmount(),
					a.getMaintenanceCharge(), a.getEndOn(), a.getDueDay(), a.getNoticeDays(), a.getReason(),
					a.getChanges(), a.getApprovedBy(), a.getCreatedAt());
		}
	}

	public record TermsResponse(LocalDate on, BigDecimal rentAmount, BigDecimal maintenanceCharge, LocalDate endOn,
			int dueDay, int noticeDays) {
	}

	public record RenewalRequest(
			LocalDate startOn,
			@NotNull LocalDate endOn,
			@NotNull @DecimalMin("0.01") BigDecimal rentAmount,
			@DecimalMin("0") BigDecimal maintenanceCharge,
			@DecimalMin("0") BigDecimal depositAmount,
			@NotNull LocalDate respondBy,
			@Size(max = 500) String note) {
	}

	public record RenewalResponseRequest(@NotNull Boolean accept, @Size(max = 500) String note) {
	}

	public record RenewalResponse(UUID id, UUID leaseId, LocalDate startOn, LocalDate endOn, BigDecimal rentAmount,
			BigDecimal maintenanceCharge, BigDecimal depositAmount, LocalDate respondBy, RenewalStatus status,
			String note, Instant respondedAt, UUID successorLeaseId, Instant createdAt) {

		public static RenewalResponse from(RenewalOffer r) {
			return new RenewalResponse(r.getId(), r.getLeaseId(), r.getStartOn(), r.getEndOn(), r.getRentAmount(),
					r.getMaintenanceCharge(), r.getDepositAmount(), r.getRespondBy(), r.getStatus(), r.getNote(),
					r.getRespondedAt(), r.getSuccessorLeaseId(), r.getCreatedAt());
		}
	}

	public record MoveOutRequest(@NotNull LocalDate movedOutOn, @Size(max = 2000) String notes) {
	}
}
