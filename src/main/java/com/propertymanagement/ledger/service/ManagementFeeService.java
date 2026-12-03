package com.propertymanagement.ledger.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.domain.PaymentMethod;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.ReceiptRepository;
import com.propertymanagement.billing.service.NumberSequenceService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.domain.ManagementFeeInvoice;
import com.propertymanagement.ledger.domain.ManagementFeeStatus;
import com.propertymanagement.ledger.repository.ManagementFeeInvoiceRepository;
import com.propertymanagement.ledger.web.dto.ManagementFeeDtos;
import com.propertymanagement.portfolio.domain.FeeAgreement;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.repository.FeeAgreementRepository;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Raises management-fee invoices on owners and records payment including TDS deducted. */
@Service
public class ManagementFeeService {

	private final ManagementFeeInvoiceRepository invoiceRepository;
	private final FeeAgreementRepository feeAgreementRepository;
	private final ReceiptRepository receiptRepository;
	private final UnitRepository unitRepository;
	private final OwnerRepository ownerRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final NumberSequenceService numberSequenceService;
	private final LedgerService ledgerService;
	private final AuditService auditService;

	public ManagementFeeService(ManagementFeeInvoiceRepository invoiceRepository,
			FeeAgreementRepository feeAgreementRepository, ReceiptRepository receiptRepository,
			UnitRepository unitRepository, OwnerRepository ownerRepository, PropertyService propertyService,
			AccessService accessService, NumberSequenceService numberSequenceService, LedgerService ledgerService,
			AuditService auditService) {
		this.invoiceRepository = invoiceRepository;
		this.feeAgreementRepository = feeAgreementRepository;
		this.receiptRepository = receiptRepository;
		this.unitRepository = unitRepository;
		this.ownerRepository = ownerRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.numberSequenceService = numberSequenceService;
		this.ledgerService = ledgerService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<ManagementFeeDtos.Response> list(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return invoiceRepository.findAllByPropertyIdOrderByIssuedOnDesc(propertyId).stream()
				.map(invoice -> ManagementFeeDtos.Response.from(invoice, ownerName(invoice.getOwnerId())))
				.toList();
	}

	@Transactional(readOnly = true)
	public ManagementFeeDtos.Response detail(UUID propertyId, UUID invoiceId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		ManagementFeeInvoice invoice = require(propertyId, invoiceId);
		return ManagementFeeDtos.Response.from(invoice, ownerName(invoice.getOwnerId()));
	}

	@Transactional
	public ManagementFeeDtos.Response issue(UUID propertyId, ManagementFeeDtos.IssueRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		YearMonth period = parsePeriod(request.period());
		boolean duplicate = request.ownerId() == null
				? invoiceRepository.existsByPropertyIdAndPeriodLabelAndOwnerIdIsNull(propertyId, period.toString())
				: invoiceRepository.existsByPropertyIdAndPeriodLabelAndOwnerId(propertyId, period.toString(),
						request.ownerId());
		if (duplicate) {
			throw ApiException.conflict("MANAGEMENT_FEE_EXISTS",
					"A management-fee invoice already exists for this period");
		}
		FeeAgreement agreement = findAgreement(propertyId, request.ownerId(), period.atEndOfMonth());
		int units = unitRepository.findAllByPropertyIdOrderByLabelAsc(propertyId).size();
		BigDecimal collected = collectedIn(propertyId, period);
		BigDecimal baseFee = agreement.calculateFee(collected, units);
		if (baseFee.signum() <= 0) {
			throw ApiException.badRequest("FEE_ZERO", "The fee agreement produces a zero management fee");
		}
		BigDecimal gst = agreement.gstOn(baseFee);
		BigDecimal total = baseFee.add(gst).setScale(2, RoundingMode.HALF_UP);

		LocalDate issuedOn = LocalDate.now();
		ManagementFeeInvoice invoice = new ManagementFeeInvoice();
		invoice.setPropertyId(propertyId);
		invoice.setOwnerId(request.ownerId());
		invoice.setInvoiceNo(numberSequenceService.next("MF", issuedOn));
		invoice.setPeriodLabel(period.toString());
		invoice.setBaseFee(baseFee);
		invoice.setGstRate(agreement.getGstRate());
		invoice.setGstAmount(gst);
		invoice.setTotal(total);
		invoice.setStatus(ManagementFeeStatus.ISSUED);
		invoice.setIssuedOn(issuedOn);
		invoice.setDueOn(request.dueOn() == null ? issuedOn.plusDays(7) : request.dueOn());
		invoiceRepository.save(invoice);

		var entry = ledgerService.post("MGMT_FEE_ISSUED:" + invoice.getId(), "MANAGEMENT_FEE", invoice.getId(),
				issuedOn, "Management fee " + invoice.getInvoiceNo(), propertyId, principal.id(),
				List.of(LedgerService.PostingLine.debit(AccountCodes.OWNER_RECEIVABLE, total,
								"Management fee " + invoice.getInvoiceNo(), propertyId, null),
						LedgerService.PostingLine.credit(AccountCodes.MANAGEMENT_FEE_INCOME, baseFee,
								"Management fee " + invoice.getInvoiceNo(), propertyId, null),
						LedgerService.PostingLine.credit(AccountCodes.GST_PAYABLE, gst,
								"GST on management fee " + invoice.getInvoiceNo(), propertyId, null)));
		invoice.setJournalEntryId(entry == null ? null : entry.getId());
		invoiceRepository.save(invoice);
		auditService.record("management_fee.issued", "ManagementFeeInvoice", invoice.getId(), null,
				Map.of("invoiceNo", invoice.getInvoiceNo(), "baseFee", baseFee, "gst", gst, "total", total));
		return ManagementFeeDtos.Response.from(invoice, ownerName(invoice.getOwnerId()));
	}

	@Transactional
	public ManagementFeeDtos.Response pay(UUID propertyId, UUID invoiceId, ManagementFeeDtos.PayRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		ManagementFeeInvoice invoice = require(propertyId, invoiceId);
		if (invoice.getStatus() == ManagementFeeStatus.PAID) {
			return ManagementFeeDtos.Response.from(invoice, ownerName(invoice.getOwnerId()));
		}
		BigDecimal payable = invoice.balance();
		BigDecimal tds = request.tdsAmount() == null ? BigDecimal.ZERO
				: request.tdsAmount().setScale(2, RoundingMode.HALF_UP);
		if (tds.signum() < 0 || tds.compareTo(payable) > 0) {
			throw ApiException.badRequest("INVALID_TDS_AMOUNT",
					"TDS must be between zero and the outstanding balance");
		}
		BigDecimal cash = payable.subtract(tds);
		List<LedgerService.PostingLine> postings = new java.util.ArrayList<>();
		if (cash.signum() > 0) {
			postings.add(LedgerService.PostingLine.debit(AccountCodes.BANK, cash,
					"Management fee received " + invoice.getInvoiceNo(), propertyId, null));
		}
		if (tds.signum() > 0) {
			postings.add(LedgerService.PostingLine.debit(AccountCodes.TDS_RECEIVABLE, tds,
					"TDS on management fee " + invoice.getInvoiceNo(), propertyId, null));
		}
		postings.add(LedgerService.PostingLine.credit(AccountCodes.OWNER_RECEIVABLE, payable,
				"Management fee settled " + invoice.getInvoiceNo(), propertyId, null));
		ledgerService.post("MGMT_FEE_PAID:" + invoice.getId(), "MANAGEMENT_FEE_PAYMENT", invoice.getId(),
				request.paidOn(), "Management fee payment " + invoice.getInvoiceNo(), propertyId, principal.id(),
				postings);

		invoice.setTdsAmount(invoice.getTdsAmount().add(tds));
		invoice.setPaidAmount(invoice.getPaidAmount().add(payable));
		invoice.setPaidOn(request.paidOn());
		invoice.setReference(request.reference() == null ? null : request.reference().trim());
		invoice.refreshStatus();
		invoiceRepository.save(invoice);
		auditService.record("management_fee.paid", "ManagementFeeInvoice", invoice.getId(), null,
				Map.of("invoiceNo", invoice.getInvoiceNo(), "cash", cash, "tds", tds));
		return ManagementFeeDtos.Response.from(invoice, ownerName(invoice.getOwnerId()));
	}

	@Transactional(readOnly = true)
	public ManagementFeeInvoice require(UUID propertyId, UUID invoiceId) {
		return invoiceRepository.findByIdAndPropertyId(invoiceId, propertyId)
				.orElseThrow(() -> ApiException.notFound("MANAGEMENT_FEE_NOT_FOUND",
						"Management-fee invoice not found"));
	}

	private FeeAgreement findAgreement(UUID propertyId, UUID ownerId, LocalDate on) {
		List<FeeAgreement> agreements = feeAgreementRepository
				.findAllByPropertyIdOrderByEffectiveFromDesc(propertyId);
		List<FeeAgreement> active = agreements.stream().filter(agreement -> agreement.isActiveOn(on)).toList();
		FeeAgreement chosen = active.stream()
				.filter(agreement -> ownerId == null ? agreement.getOwnerId() == null
						: ownerId.equals(agreement.getOwnerId()))
				.findFirst()
				.orElseGet(() -> active.stream().filter(agreement -> agreement.getOwnerId() == null)
						.findFirst().orElse(null));
		if (chosen == null) {
			throw ApiException.badRequest("FEE_AGREEMENT_REQUIRED",
					"No management-fee agreement is active for this property and period");
		}
		return chosen;
	}

	private BigDecimal collectedIn(UUID propertyId, YearMonth period) {
		return receiptRepository.findAllByPropertyIdAndStatusAndReceivedOnBetween(propertyId,
						ReceiptStatus.CLEARED, period.atDay(1), period.atEndOfMonth()).stream()
				.filter(receipt -> isCollection(receipt.getMethod()))
				.map(Receipt::getAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static boolean isCollection(PaymentMethod method) {
		return method == PaymentMethod.CASH || method == PaymentMethod.CHEQUE || method == PaymentMethod.UPI
				|| method == PaymentMethod.BANK_TRANSFER || method == PaymentMethod.GATEWAY;
	}

	private String ownerName(UUID ownerId) {
		if (ownerId == null) {
			return null;
		}
		return ownerRepository.findById(ownerId).map(Owner::getLegalName).orElse(null);
	}

	private YearMonth parsePeriod(String value) {
		try {
			return YearMonth.parse(value);
		} catch (DateTimeParseException | NullPointerException ex) {
			throw ApiException.badRequest("INVALID_PERIOD", "Period must be in YYYY-MM format");
		}
	}
}
