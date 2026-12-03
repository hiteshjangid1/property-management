package com.propertymanagement.owner.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.owner.domain.DistributionStatus;
import com.propertymanagement.owner.domain.OwnerDistribution;
import com.propertymanagement.owner.domain.OwnerInvestor;
import com.propertymanagement.owner.domain.OwnerPayout;
import com.propertymanagement.owner.domain.PayoutStatus;
import com.propertymanagement.owner.repository.OwnerDistributionRepository;
import com.propertymanagement.owner.repository.OwnerInvestorRepository;
import com.propertymanagement.owner.repository.OwnerPayoutRepository;
import com.propertymanagement.owner.web.dto.DistributionDtos;
import com.propertymanagement.portfolio.service.OwnerService;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Owner distributions for multi-investor entities. An owner (company, trust, HUF) can record its
 * investors and split a payout by their share. Shares must total 100% before a split is generated.
 */
@Service
public class OwnerDistributionService {

	private final OwnerInvestorRepository investorRepository;
	private final OwnerDistributionRepository distributionRepository;
	private final OwnerPayoutRepository payoutRepository;
	private final OwnerService ownerService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public OwnerDistributionService(OwnerInvestorRepository investorRepository,
			OwnerDistributionRepository distributionRepository, OwnerPayoutRepository payoutRepository,
			OwnerService ownerService, PropertyService propertyService, AccessService accessService,
			AuditService auditService) {
		this.investorRepository = investorRepository;
		this.distributionRepository = distributionRepository;
		this.payoutRepository = payoutRepository;
		this.ownerService = ownerService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<OwnerInvestor> investors(UUID ownerId) {
		ownerService.require(ownerId);
		return investorRepository.findAllByOwnerIdOrderByCreatedAtAsc(ownerId);
	}

	@Transactional
	public OwnerInvestor addInvestor(UUID ownerId, DistributionDtos.InvestorRequest request) {
		ownerService.require(ownerId);
		if (investorRepository.existsByOwnerIdAndNameIgnoreCase(ownerId, request.name().trim())) {
			throw ApiException.conflict("INVESTOR_EXISTS",
					"An investor with this name already exists for the owner");
		}
		OwnerInvestor investor = new OwnerInvestor();
		investor.setOwnerId(ownerId);
		apply(investor, request);
		investorRepository.save(investor);
		auditService.record("owner_investor.created", "OwnerInvestor", investor.getId(), null,
				Map.of("ownerId", ownerId.toString(), "name", investor.getName(),
						"sharePct", investor.getSharePct()));
		return investor;
	}

	@Transactional
	public OwnerInvestor updateInvestor(UUID ownerId, UUID investorId,
			DistributionDtos.InvestorRequest request) {
		ownerService.require(ownerId);
		OwnerInvestor investor = investorRepository.findByIdAndOwnerId(investorId, ownerId)
				.orElseThrow(() -> ApiException.notFound("INVESTOR_NOT_FOUND", "Investor not found"));
		Map<String, Object> before = Map.of("name", investor.getName(),
				"sharePct", investor.getSharePct());
		apply(investor, request);
		investorRepository.save(investor);
		auditService.record("owner_investor.updated", "OwnerInvestor", investor.getId(), before,
				Map.of("name", investor.getName(), "sharePct", investor.getSharePct()));
		return investor;
	}

	@Transactional
	public void deleteInvestor(UUID ownerId, UUID investorId) {
		ownerService.require(ownerId);
		OwnerInvestor investor = investorRepository.findByIdAndOwnerId(investorId, ownerId)
				.orElseThrow(() -> ApiException.notFound("INVESTOR_NOT_FOUND", "Investor not found"));
		investorRepository.delete(investor);
		auditService.record("owner_investor.deleted", "OwnerInvestor", investor.getId(),
				Map.of("name", investor.getName()), null);
	}

	@Transactional
	public DistributionDtos.GenerateResponse generate(UUID propertyId, UUID ownerId, UUID payoutId,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		ownerService.require(ownerId);
		OwnerPayout payout = payoutRepository.findByIdAndPropertyId(payoutId, propertyId)
				.filter(found -> found.getOwnerId().equals(ownerId))
				.orElseThrow(() -> ApiException.notFound("PAYOUT_NOT_FOUND", "Owner payout not found"));
		if (payout.getStatus() == PayoutStatus.CANCELLED) {
			throw ApiException.conflict("PAYOUT_CANCELLED", "A cancelled payout cannot be distributed");
		}
		List<OwnerDistribution> existing = distributionRepository
				.findAllByPayoutIdOrderByCreatedAtAsc(payoutId);
		if (!existing.isEmpty()) {
			return response(payoutId, payout.getAmount(), existing);
		}

		List<OwnerInvestor> investors = investorRepository.findAllByOwnerIdOrderByCreatedAtAsc(ownerId);
		if (investors.isEmpty()) {
			throw ApiException.conflict("INVESTORS_REQUIRED",
					"Record the entity's investors before splitting a payout");
		}
		BigDecimal totalShare = investors.stream().map(OwnerInvestor::getSharePct)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		if (totalShare.compareTo(BigDecimal.valueOf(100)) != 0) {
			throw ApiException.conflict("INVESTOR_SHARES_INCOMPLETE",
					"Investor shares must total 100% (currently " + totalShare + "%)");
		}

		BigDecimal total = money(payout.getAmount());
		List<OwnerDistribution> created = new ArrayList<>();
		BigDecimal allocated = BigDecimal.ZERO;
		for (int index = 0; index < investors.size(); index++) {
			OwnerInvestor investor = investors.get(index);
			BigDecimal amount = index == investors.size() - 1
					? total.subtract(allocated)
					: money(total.multiply(investor.getSharePct())
							.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
			allocated = allocated.add(amount);
			OwnerDistribution distribution = new OwnerDistribution();
			distribution.setOwnerId(ownerId);
			distribution.setPropertyId(propertyId);
			distribution.setPayoutId(payoutId);
			distribution.setInvestorId(investor.getId());
			distribution.setAmount(amount);
			distribution.setStatus(DistributionStatus.PENDING);
			distributionRepository.save(distribution);
			created.add(distribution);
		}
		auditService.record("owner_distribution.generated", "OwnerPayout", payoutId, null,
				Map.of("ownerId", ownerId.toString(), "investors", created.size(), "total", total));
		return response(payoutId, total, created);
	}

	@Transactional(readOnly = true)
	public List<DistributionDtos.DistributionResponse> list(UUID propertyId, UUID ownerId,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		ownerService.require(ownerId);
		return distributionRepository.findAllByOwnerIdAndPropertyIdOrderByCreatedAtDesc(ownerId, propertyId)
				.stream()
				.map(distribution -> DistributionDtos.DistributionResponse.from(distribution,
						investorName(distribution.getInvestorId())))
				.toList();
	}

	@Transactional
	public DistributionDtos.DistributionResponse pay(UUID propertyId, UUID ownerId, UUID distributionId,
			DistributionDtos.PayRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		ownerService.require(ownerId);
		OwnerDistribution distribution = distributionRepository.findByIdAndPropertyId(distributionId, propertyId)
				.filter(found -> found.getOwnerId().equals(ownerId))
				.orElseThrow(() -> ApiException.notFound("DISTRIBUTION_NOT_FOUND", "Distribution not found"));
		if (distribution.getStatus() == DistributionStatus.PAID) {
			return DistributionDtos.DistributionResponse.from(distribution,
					investorName(distribution.getInvestorId()));
		}
		distribution.setStatus(DistributionStatus.PAID);
		distribution.setPaidOn(request.paidOn());
		distribution.setReference(request.reference());
		distributionRepository.save(distribution);
		auditService.record("owner_distribution.paid", "OwnerDistribution", distribution.getId(), null,
				Map.of("paidOn", request.paidOn().toString(),
						"reference", request.reference() == null ? "" : request.reference()));
		return DistributionDtos.DistributionResponse.from(distribution,
				investorName(distribution.getInvestorId()));
	}

	private DistributionDtos.GenerateResponse response(UUID payoutId, BigDecimal total,
			List<OwnerDistribution> distributions) {
		List<DistributionDtos.DistributionResponse> rows = distributions.stream()
				.map(distribution -> DistributionDtos.DistributionResponse.from(distribution,
						investorName(distribution.getInvestorId())))
				.toList();
		return new DistributionDtos.GenerateResponse(payoutId, money(total), rows);
	}

	private String investorName(UUID investorId) {
		return investorRepository.findById(investorId).map(OwnerInvestor::getName).orElse(null);
	}

	private void apply(OwnerInvestor investor, DistributionDtos.InvestorRequest request) {
		investor.setName(request.name().trim());
		investor.setEmail(request.email() == null || request.email().isBlank() ? null
				: request.email().trim().toLowerCase(Locale.ROOT));
		String pan = request.pan() == null || request.pan().isBlank() ? null
				: request.pan().trim().toUpperCase(Locale.ROOT);
		if (pan != null && !pan.matches("[A-Z]{5}[0-9]{4}[A-Z]")) {
			throw ApiException.badRequest("INVALID_PAN", "PAN must be in the format ABCDE1234F");
		}
		investor.setPan(pan);
		investor.setSharePct(request.sharePct());
	}

	private static BigDecimal money(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
	}
}
