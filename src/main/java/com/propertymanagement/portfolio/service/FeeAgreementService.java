package com.propertymanagement.portfolio.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.portfolio.domain.FeeAgreement;
import com.propertymanagement.portfolio.domain.FeeType;
import com.propertymanagement.portfolio.repository.FeeAgreementRepository;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class FeeAgreementService {

	private static final BigDecimal MAX_GST = new BigDecimal("28");

	private final FeeAgreementRepository feeAgreementRepository;
	private final OwnerRepository ownerRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public FeeAgreementService(FeeAgreementRepository feeAgreementRepository, OwnerRepository ownerRepository,
			PropertyService propertyService, AccessService accessService, AuditService auditService) {
		this.feeAgreementRepository = feeAgreementRepository;
		this.ownerRepository = ownerRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<FeeAgreement> list(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return feeAgreementRepository.findAllByPropertyIdOrderByEffectiveFromDesc(propertyId);
	}

	@Transactional(readOnly = true)
	public List<FeeAgreement> active(UUID propertyId, LocalDate onDate, UserPrincipal principal) {
		LocalDate date = onDate == null ? LocalDate.now() : onDate;
		return list(propertyId, principal).stream()
				.filter(agreement -> agreement.isActiveOn(date))
				.toList();
	}

	@Transactional
	public FeeAgreement create(UUID propertyId, FeeAgreementCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		validate(propertyId, command, null);

		FeeAgreement agreement = new FeeAgreement();
		agreement.setId(UUID.randomUUID());
		agreement.setPropertyId(propertyId);
		apply(agreement, command);
		feeAgreementRepository.save(agreement);
		auditService.record("fee_agreement.created", "FeeAgreement", agreement.getId(), null,
				snapshot(agreement));
		return agreement;
	}

	@Transactional
	public FeeAgreement update(UUID propertyId, UUID agreementId, FeeAgreementCommand command,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		FeeAgreement agreement = require(propertyId, agreementId);
		validate(propertyId, command, agreementId);

		Map<String, Object> before = snapshot(agreement);
		apply(agreement, command);
		feeAgreementRepository.save(agreement);
		auditService.record("fee_agreement.updated", "FeeAgreement", agreement.getId(), before,
				snapshot(agreement));
		return agreement;
	}

	@Transactional
	public void delete(UUID propertyId, UUID agreementId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		FeeAgreement agreement = require(propertyId, agreementId);
		auditService.record("fee_agreement.deleted", "FeeAgreement", agreement.getId(), snapshot(agreement),
				null);
		feeAgreementRepository.delete(agreement);
	}

	private FeeAgreement require(UUID propertyId, UUID agreementId) {
		return feeAgreementRepository.findByIdAndPropertyId(agreementId, propertyId)
				.orElseThrow(() -> ApiException.notFound("FEE_AGREEMENT_NOT_FOUND", "Fee agreement not found"));
	}

	private void validate(UUID propertyId, FeeAgreementCommand command, UUID excludeId) {
		if (command.feeType() == null) {
			throw ApiException.badRequest("FEE_TYPE_REQUIRED", "Fee type is required");
		}
		if (command.rate() == null || command.rate().signum() < 0) {
			throw ApiException.badRequest("INVALID_FEE_RATE", "Fee rate cannot be negative");
		}
		if (command.feeType() == FeeType.PERCENT_OF_COLLECTION
				&& command.rate().compareTo(new BigDecimal("100")) > 0) {
			throw ApiException.badRequest("INVALID_FEE_RATE", "Percentage fee cannot exceed 100");
		}
		if (command.minimumFee() != null && command.minimumFee().signum() < 0) {
			throw ApiException.badRequest("INVALID_MINIMUM_FEE", "Minimum fee cannot be negative");
		}
		BigDecimal gst = command.gstRate() == null ? new BigDecimal("18") : command.gstRate();
		if (gst.signum() < 0 || gst.compareTo(MAX_GST) > 0) {
			throw ApiException.badRequest("INVALID_GST_RATE", "GST rate must be between 0 and 28");
		}
		if (command.approvalThreshold() != null && command.approvalThreshold().signum() < 0) {
			throw ApiException.badRequest("INVALID_APPROVAL_THRESHOLD",
					"Approval threshold cannot be negative");
		}
		if (command.effectiveFrom() == null) {
			throw ApiException.badRequest("EFFECTIVE_FROM_REQUIRED", "Effective-from date is required");
		}
		if (command.effectiveTo() != null && command.effectiveTo().isBefore(command.effectiveFrom())) {
			throw ApiException.badRequest("INVALID_EFFECTIVE_RANGE",
					"Effective-to date cannot be before effective-from");
		}
		if (command.ownerId() != null && !ownerRepository.existsById(command.ownerId())) {
			throw ApiException.badRequest("INVALID_OWNER", "Owner does not exist");
		}

		for (FeeAgreement existing : feeAgreementRepository
				.findAllByPropertyIdOrderByEffectiveFromDesc(propertyId)) {
			if (excludeId != null && existing.getId().equals(excludeId)) {
				continue;
			}
			if (Objects.equals(existing.getOwnerId(), command.ownerId())
					&& existing.getFeeType() == command.feeType()
					&& existing.overlaps(command.effectiveFrom(), command.effectiveTo())) {
				throw ApiException.conflict("FEE_AGREEMENT_OVERLAP",
						"An agreement of this type already covers part of that period");
			}
		}
	}

	private void apply(FeeAgreement agreement, FeeAgreementCommand command) {
		agreement.setOwnerId(command.ownerId());
		agreement.setFeeType(command.feeType());
		agreement.setRate(command.rate());
		agreement.setMinimumFee(command.minimumFee() == null ? BigDecimal.ZERO : command.minimumFee());
		agreement.setGstRate(command.gstRate() == null ? new BigDecimal("18.00") : command.gstRate());
		agreement.setApprovalThreshold(
				command.approvalThreshold() == null ? new BigDecimal("10000") : command.approvalThreshold());
		agreement.setEffectiveFrom(command.effectiveFrom());
		agreement.setEffectiveTo(command.effectiveTo());
	}

	private Map<String, Object> snapshot(FeeAgreement agreement) {
		return AuditService.snapshot(
				"ownerId", agreement.getOwnerId(),
				"feeType", agreement.getFeeType() == null ? null : agreement.getFeeType().name(),
				"rate", agreement.getRate(),
				"minimumFee", agreement.getMinimumFee(),
				"gstRate", agreement.getGstRate(),
				"approvalThreshold", agreement.getApprovalThreshold(),
				"effectiveFrom", agreement.getEffectiveFrom(),
				"effectiveTo", agreement.getEffectiveTo());
	}

	public record FeeAgreementCommand(UUID ownerId, FeeType feeType, BigDecimal rate, BigDecimal minimumFee,
			BigDecimal gstRate, BigDecimal approvalThreshold, LocalDate effectiveFrom, LocalDate effectiveTo) {
	}
}
