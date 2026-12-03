package com.propertymanagement.billing.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.domain.ChargeType;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceLine;
import com.propertymanagement.billing.domain.Money;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.lease.domain.DeductionCategory;
import com.propertymanagement.lease.domain.Deposit;
import com.propertymanagement.lease.domain.DepositDeduction;
import com.propertymanagement.lease.domain.DepositStatus;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.repository.DepositDeductionRepository;
import com.propertymanagement.lease.repository.DepositRepository;
import com.propertymanagement.lease.service.LeaseService;
import com.propertymanagement.lease.web.dto.LeaseDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Settles a security deposit at move-out. Every deduction becomes money owed by the tenant
 * (unpaid rent already invoiced, or a new invoice for damage, cleaning and the rest) and is paid
 * from the deposit through a {@code DEPOSIT_ADJUSTMENT} receipt, so the deposit liability, the
 * tenant's account and the ledger always agree. What is left is the refund.
 */
@Service
public class DepositDispositionService {

	private final LeaseService leaseService;
	private final DepositRepository depositRepository;
	private final DepositDeductionRepository deductionRepository;
	private final InvoiceService invoiceService;
	private final ReceiptService receiptService;
	private final DuesService duesService;
	private final AuditService auditService;

	public DepositDispositionService(LeaseService leaseService, DepositRepository depositRepository,
			DepositDeductionRepository deductionRepository, InvoiceService invoiceService,
			ReceiptService receiptService, DuesService duesService, AuditService auditService) {
		this.leaseService = leaseService;
		this.depositRepository = depositRepository;
		this.deductionRepository = deductionRepository;
		this.invoiceService = invoiceService;
		this.receiptService = receiptService;
		this.duesService = duesService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public BillingDtos.DispositionResponse view(Lease lease) {
		Deposit deposit = leaseService.requireDeposit(lease.getId());
		return response(deposit, deductionRepository.findAllByDepositIdOrderByCreatedAtAsc(deposit.getId()), null, null);
	}

	@Transactional
	public BillingDtos.DispositionResponse dispose(UUID propertyId, UUID leaseId,
			BillingDtos.DispositionRequest request, UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		if (!EnumSet.of(LeaseStatus.ENDED, LeaseStatus.TERMINATED).contains(lease.getStatus())) {
			throw ApiException.conflict("LEASE_NOT_ENDED", "Record the move-out before settling the deposit");
		}
		Deposit deposit = leaseService.requireDeposit(leaseId);
		if (deposit.getStatus() != DepositStatus.HELD) {
			throw ApiException.conflict("DEPOSIT_NOT_HELD", "This deposit has already been settled");
		}
		List<BillingDtos.DeductionRequest> items = request.deductions() == null ? List.of() : request.deductions();
		BigDecimal total = BigDecimal.ZERO;
		BigDecimal unpaidRent = BigDecimal.ZERO;
		List<InvoiceLine> charges = new ArrayList<>();
		for (BillingDtos.DeductionRequest item : items) {
			BigDecimal amount = Money.round(item.amount());
			if (amount.signum() <= 0) {
				throw ApiException.badRequest("INVALID_DEDUCTION", "Deductions must be positive");
			}
			total = total.add(amount);
			if (item.category() == DeductionCategory.UNPAID_RENT) {
				unpaidRent = unpaidRent.add(amount);
			} else {
				charges.add(InvoiceLine.of(chargeType(item.category()), describe(item), amount));
			}
		}
		if (total.compareTo(deposit.getAmountHeld()) > 0) {
			throw ApiException.badRequest("DEDUCTIONS_EXCEED_DEPOSIT",
					"Deductions cannot exceed the deposit held (Rs. " + deposit.getAmountHeld().stripTrailingZeros()
							.toPlainString() + ")");
		}
		BigDecimal owed = duesService.dues(leaseId, null).totalDue();
		if (unpaidRent.compareTo(owed) > 0) {
			throw ApiException.badRequest("DEDUCTION_EXCEEDS_DUES",
					"The unpaid-rent deduction is more than the tenant owes (Rs. " + owed.stripTrailingZeros()
							.toPlainString() + ")");
		}

		Invoice chargeInvoice = charges.isEmpty() ? null : invoiceService.chargeDeductions(lease, charges);
		Receipt adjustment = total.signum() > 0
				? receiptService.depositAdjustment(lease, total, chargeInvoice == null ? null : chargeInvoice.getId(),
						principal)
				: null;

		List<DepositDeduction> saved = new ArrayList<>();
		for (BillingDtos.DeductionRequest item : items) {
			DepositDeduction deduction = new DepositDeduction();
			deduction.setDepositId(deposit.getId());
			deduction.setCategory(item.category());
			deduction.setDescription(describe(item));
			deduction.setAmount(Money.round(item.amount()));
			deduction.setInvoiceId(item.category() == DeductionCategory.UNPAID_RENT || chargeInvoice == null
					? null : chargeInvoice.getId());
			saved.add(deductionRepository.save(deduction));
		}

		Map<String, Object> before = AuditService.snapshot("status", deposit.getStatus().name(),
				"amountHeld", deposit.getAmountHeld());
		deposit.setDeductionsTotal(total);
		deposit.setRefundAmount(deposit.getAmountHeld().subtract(total));
		deposit.setDisposedOn(LocalDate.now());
		deposit.setStatus(DepositStatus.DISPOSED);
		depositRepository.save(deposit);
		auditService.record("deposit.disposed", "Deposit", deposit.getId(), before, AuditService.snapshot(
				"status", deposit.getStatus().name(), "deductions", total, "refundAmount", deposit.getRefundAmount(),
				"items", saved.size()));
		return response(deposit, saved, chargeInvoice, adjustment);
	}

	private BillingDtos.DispositionResponse response(Deposit deposit, List<DepositDeduction> deductions,
			Invoice invoice, Receipt receipt) {
		return new BillingDtos.DispositionResponse(LeaseDtos.DepositResponse.from(deposit),
				deductions.stream().map(d -> new BillingDtos.DeductionResponse(d.getId(), d.getCategory(),
						d.getDescription(), d.getAmount(), d.getInvoiceId())).toList(),
				invoice == null ? null : invoice.getId(), receipt == null ? null : receipt.getId());
	}

	private static ChargeType chargeType(DeductionCategory category) {
		return switch (category) {
			case DAMAGE -> ChargeType.DAMAGE;
			case CLEANING -> ChargeType.CLEANING;
			case UTILITIES -> ChargeType.UTILITIES;
			case OTHER, UNPAID_RENT -> ChargeType.MISCELLANEOUS;
		};
	}

	private static String describe(BillingDtos.DeductionRequest item) {
		if (item.description() != null && !item.description().isBlank()) {
			return item.description().trim();
		}
		if (item.category() == DeductionCategory.OTHER) {
			throw ApiException.badRequest("DEDUCTION_REASON_REQUIRED", "Describe deductions in the OTHER category");
		}
		return switch (item.category()) {
			case UNPAID_RENT -> "Unpaid rent and charges";
			case DAMAGE -> "Damage beyond normal wear and tear";
			case CLEANING -> "Cleaning at move-out";
			case UTILITIES -> "Unpaid utilities";
			case OTHER -> "Other";
		};
	}
}
