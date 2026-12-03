package com.propertymanagement.lease.web.dto;

import com.propertymanagement.lease.domain.AgreementType;
import com.propertymanagement.lease.domain.Deposit;
import com.propertymanagement.lease.domain.DepositStatus;
import com.propertymanagement.lease.domain.IdType;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.domain.Notice;
import com.propertymanagement.lease.domain.NoticeKind;
import com.propertymanagement.lease.domain.NoticeStatus;
import com.propertymanagement.lease.domain.PartyRole;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.domain.PoliceVerificationStatus;
import com.propertymanagement.lease.domain.ProrationRule;
import com.propertymanagement.lease.domain.TdsDeductor;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class LeaseDtos {

	private LeaseDtos() {
	}

	public record LeaseRequest(
			@NotNull UUID unitId,
			@NotNull AgreementType agreementType,
			@NotNull LocalDate startOn,
			@NotNull LocalDate endOn,
			@Min(0) @Max(24) Integer lockInMonths,
			@Min(0) @Max(180) Integer noticeDays,
			@NotNull @DecimalMin("0.01") BigDecimal rentAmount,
			@Min(1) @Max(28) Integer dueDay,
			@DecimalMin("0") @DecimalMax("100") BigDecimal escalationPct,
			@DecimalMin("0") BigDecimal depositAmount,
			@Min(0) @Max(12) Integer depositMonths,
			@Min(0) @Max(180) Integer depositRefundDays,
			@DecimalMin("0") BigDecimal stampDuty,
			@Size(max = 100) String estampRef,
			@Size(max = 100) String registrationNo,
			LocalDate registeredOn,
			Boolean tdsApplicable,
			@DecimalMin("0") @DecimalMax("30") BigDecimal tdsRate,
			TdsDeductor tdsDeductor,
			@DecimalMin("0") BigDecimal maintenanceCharge,
			Boolean maintenanceIncluded,
			ProrationRule prorationRule,
			@DecimalMin("0") BigDecimal lateFeeFlat,
			@DecimalMin("0") @DecimalMax("100") BigDecimal lateFeePct,
			@Min(0) @Max(30) Integer graceDays,
			@Size(max = 500) String kycWaiverReason) {
	}

	public record LeaseResponse(UUID id, UUID propertyId, UUID unitId, AgreementType agreementType,
			LeaseStatus status, LocalDate startOn, LocalDate endOn, int lockInMonths, int noticeDays,
			BigDecimal rentAmount, int dueDay, BigDecimal escalationPct, BigDecimal depositAmount,
			int depositMonths, int depositRefundDays, BigDecimal stampDuty, String estampRef,
			String registrationNo, LocalDate registeredOn, boolean tdsApplicable, BigDecimal tdsRate,
			TdsDeductor tdsDeductor, BigDecimal maintenanceCharge, boolean maintenanceIncluded,
			ProrationRule prorationRule, BigDecimal lateFeeFlat, BigDecimal lateFeePct, int graceDays,
			String kycWaiverReason, Instant signedAt, Instant terminatedAt, String terminatedReason,
			Instant createdAt, UUID previousLeaseId, Instant sentForSignatureAt, LocalDate movedOutOn,
			String moveOutNotes) {

		public static LeaseResponse from(Lease lease) {
			return new LeaseResponse(
					lease.getId(), lease.getPropertyId(), lease.getUnitId(), lease.getAgreementType(),
					lease.getStatus(), lease.getStartOn(), lease.getEndOn(), lease.getLockInMonths(),
					lease.getNoticeDays(), lease.getRentAmount(), lease.getDueDay(), lease.getEscalationPct(),
					lease.getDepositAmount(), lease.getDepositMonths(), lease.getDepositRefundDays(),
					lease.getStampDuty(), lease.getEstampRef(), lease.getRegistrationNo(),
					lease.getRegisteredOn(), lease.isTdsApplicable(), lease.getTdsRate(),
					lease.getTdsDeductor(), lease.getMaintenanceCharge(), lease.isMaintenanceIncluded(),
					lease.getProrationRule(), lease.getLateFeeFlat(), lease.getLateFeePct(),
					lease.getGraceDays(), lease.getKycWaiverReason(), lease.getSignedAt(),
					lease.getTerminatedAt(), lease.getTerminatedReason(), lease.getCreatedAt(),
					lease.getPreviousLeaseId(), lease.getSentForSignatureAt(), lease.getMovedOutOn(),
					lease.getMoveOutNotes());
		}
	}

	public record LeaseDetailResponse(LeaseResponse lease, List<PartyResponse> parties,
			DepositResponse deposit, List<NoticeResponse> notices) {
	}

	public record PartyRequest(
			UUID personId,
			@NotNull PartyRole partyRole,
			@Size(max = 255) String fullName,
			@Email @Size(max = 255) String email,
			@Size(max = 20) String phone,
			IdType idType,
			@Size(max = 50) String idNumber,
			@Size(max = 10) String pan,
			PoliceVerificationStatus policeVerificationStatus,
			UUID policeVerificationDocumentId,
			boolean portalAccess,
			LocalDate occupiesFrom,
			LocalDate occupiesTo) {
	}

	public record PartyResponse(UUID id, UUID leaseId, UUID personId, String fullName, String email,
			String phone, IdType idType, String idNumberMasked, String panMasked,
			PoliceVerificationStatus policeVerificationStatus, UUID policeVerificationDocumentId,
			PartyRole partyRole, boolean portalAccess, UUID portalUserId, LocalDate occupiesFrom,
			LocalDate occupiesTo, Instant createdAt) {

		public static PartyResponse from(LeaseParty party, Person person) {
			return new PartyResponse(
					party.getId(), party.getLeaseId(), party.getPersonId(),
					person == null ? null : person.getFullName(),
					person == null ? null : person.getEmail(),
					person == null ? null : person.getPhone(),
					person == null ? null : person.getIdType(),
					person == null ? null : mask(person.getIdNumberEnc()),
					person == null ? null : mask(person.getPanEnc()),
					person == null ? null : person.getPoliceVerificationStatus(),
					party.getPoliceVerificationDocumentId(),
					party.getPartyRole(), party.isPortalAccess(),
					person == null ? null : person.getUserId(),
					party.getOccupiesFrom(), party.getOccupiesTo(), party.getCreatedAt());
		}
	}

	public record DepositRequest(
			@NotNull @DecimalMin("0.01") BigDecimal amountHeld,
			@NotNull LocalDate receivedOn,
			LocalDate refundDueOn,
			@Size(max = 100) String reference) {
	}

	public record DepositResponse(UUID id, UUID leaseId, BigDecimal amountHeld, DepositStatus status,
			LocalDate receivedOn, LocalDate refundDueOn, LocalDate refundedOn, String reference,
			BigDecimal deductionsTotal, BigDecimal refundAmount, LocalDate disposedOn, String refundReference) {

		public static DepositResponse from(Deposit deposit) {
			if (deposit == null) {
				return null;
			}
			return new DepositResponse(deposit.getId(), deposit.getLeaseId(), deposit.getAmountHeld(),
					deposit.getStatus(), deposit.getReceivedOn(), deposit.getRefundDueOn(),
					deposit.getRefundedOn(), deposit.getReference(), deposit.getDeductionsTotal(),
					deposit.getRefundAmount(), deposit.getDisposedOn(), deposit.getRefundReference());
		}
	}

	public record RefundRequest(@Size(max = 100) String reference) {
	}

	public record NoticeRequest(
			NoticeKind kind,
			@NotNull LocalDate effectiveOn,
			@Size(max = 500) String reason,
			UUID raisedByPartyId) {
	}

	public record NoticeResponse(UUID id, UUID leaseId, UUID raisedByPartyId, NoticeKind kind,
			LocalDate effectiveOn, NoticeStatus status, String reason, Instant createdAt) {

		public static NoticeResponse from(Notice notice) {
			return new NoticeResponse(notice.getId(), notice.getLeaseId(), notice.getRaisedByPartyId(),
					notice.getKind(), notice.getEffectiveOn(), notice.getStatus(), notice.getReason(),
					notice.getCreatedAt());
		}
	}

	public record TenantLeaseResponse(LeaseResponse lease, List<PartyResponse> parties,
			DepositResponse deposit) {
	}

	public record PartyInviteResponse(UUID partyId, UUID userId, String invitationToken) {
	}

	public record TerminateRequest(@Size(max = 500) String reason) {
	}

	private static String mask(String value) {
		if (value == null || value.isBlank()) {
			return value;
		}
		if (value.length() <= 4) {
			return "****";
		}
		return "****" + value.substring(value.length() - 4);
	}
}
