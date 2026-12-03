package com.propertymanagement.billing.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.domain.BillingRules;
import com.propertymanagement.billing.domain.ChargeType;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceKind;
import com.propertymanagement.billing.domain.InvoiceLine;
import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.domain.Money;
import com.propertymanagement.billing.repository.InvoiceLineRepository;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.repository.ReceiptAllocationRepository;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseAmendment;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.domain.LeaseTerms;
import com.propertymanagement.lease.repository.LeaseAmendmentRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.lease.service.LeaseService;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.common.events.MoneyEvents;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class InvoiceService {

	/** Leases that are billed by the rent run. */
	static final Set<LeaseStatus> BILLABLE = EnumSet.of(LeaseStatus.ACTIVE, LeaseStatus.RENEWAL_OFFERED,
			LeaseStatus.MONTH_TO_MONTH, LeaseStatus.NOTICE_GIVEN);
	private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

	private final InvoiceRepository invoiceRepository;
	private final InvoiceLineRepository lineRepository;
	private final ReceiptAllocationRepository allocationRepository;
	private final LeaseRepository leaseRepository;
	private final LeaseService leaseService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AllocationService allocationService;
	private final NumberSequenceService numberSequenceService;
	private final AuditService auditService;
	private final LeaseAmendmentRepository amendmentRepository;
	private final ApplicationEventPublisher events;

	public InvoiceService(InvoiceRepository invoiceRepository, InvoiceLineRepository lineRepository,
			ReceiptAllocationRepository allocationRepository, LeaseRepository leaseRepository,
			LeaseService leaseService, PropertyService propertyService, AccessService accessService,
			AllocationService allocationService, NumberSequenceService numberSequenceService,
			AuditService auditService, LeaseAmendmentRepository amendmentRepository,
			ApplicationEventPublisher events) {
		this.amendmentRepository = amendmentRepository;
		this.events = events;
		this.invoiceRepository = invoiceRepository;
		this.lineRepository = lineRepository;
		this.allocationRepository = allocationRepository;
		this.leaseRepository = leaseRepository;
		this.leaseService = leaseService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.allocationService = allocationService;
		this.numberSequenceService = numberSequenceService;
		this.auditService = auditService;
	}

	// ---- Queries -------------------------------------------------------

	@Transactional(readOnly = true)
	public Page<Invoice> list(UUID propertyId, UUID leaseId, InvoiceStatus status, Pageable pageable,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		if (leaseId != null && status != null) {
			return invoiceRepository.findAllByPropertyIdAndLeaseIdAndStatus(propertyId, leaseId, status, pageable);
		}
		if (leaseId != null) {
			return invoiceRepository.findAllByPropertyIdAndLeaseId(propertyId, leaseId, pageable);
		}
		if (status != null) {
			return invoiceRepository.findAllByPropertyIdAndStatus(propertyId, status, pageable);
		}
		return invoiceRepository.findAllByPropertyId(propertyId, pageable);
	}

	@Transactional(readOnly = true)
	public BillingDtos.InvoiceDetailResponse detail(UUID propertyId, UUID invoiceId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return detail(require(propertyId, invoiceId));
	}

	@Transactional(readOnly = true)
	public BillingDtos.InvoiceDetailResponse detail(Invoice invoice) {
		return new BillingDtos.InvoiceDetailResponse(
				BillingDtos.InvoiceResponse.from(invoice),
				lineRepository.findAllByInvoiceIdOrderByCreatedAtAsc(invoice.getId()).stream()
						.map(BillingDtos.LineResponse::from).toList(),
				allocationRepository.findAllByInvoiceIdOrderByCreatedAtAsc(invoice.getId()).stream()
						.map(BillingDtos.AllocationResponse::from).toList());
	}

	// ---- Rent run ------------------------------------------------------

	@Transactional
	public BillingDtos.RentRunResponse rentRun(UUID propertyId, String periodText, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		YearMonth period = parsePeriod(periodText);

		List<Invoice> created = new ArrayList<>();
		int skipped = 0;
		for (Lease lease : leaseRepository.findAllByPropertyId(propertyId)) {
			if (!BILLABLE.contains(lease.getStatus())
					|| BillingRules.occupiedDays(period, lease.getStartOn(), lease.billingEnd()) == 0) {
				continue;
			}
			String runKey = lease.getId() + ":" + period;
			if (invoiceRepository.existsByRunKey(runKey)) {
				skipped++;
				continue;
			}
			created.add(billLease(lease, period, runKey));
		}
		auditService.record("rent_run.completed", "Property", propertyId, null,
				Map.of("period", period.toString(), "created", created.size(), "skipped", skipped));
		return new BillingDtos.RentRunResponse(period.toString(), created.size(), skipped,
				created.stream().map(BillingDtos.InvoiceResponse::from).toList());
	}

	private Invoice billLease(Lease lease, YearMonth period, String runKey) {
		List<InvoiceLine> lines = new ArrayList<>();
		LocalDate end = lease.billingEnd();
		boolean prorated = BillingRules.isProrated(period, lease.getStartOn(), end);
		long days = BillingRules.occupiedDays(period, lease.getStartOn(), end);
		String suffix = prorated ? " (prorated, " + days + " days)" : "";
		String label = period.format(MONTH_LABEL);
		List<LeaseAmendment> history = amendmentRepository.findAllByLeaseIdOrderByEffectiveOnAscCreatedAtAsc(lease.getId());
		BigDecimal rent = LeaseTerms.rentOn(lease, history, period.atDay(1));
		BigDecimal maintenance = LeaseTerms.maintenanceOn(lease, history, period.atDay(1));

		lines.add(InvoiceLine.of(ChargeType.RENT, "Rent for " + label + suffix,
				BillingRules.proratedRent(rent, lease.getProrationRule(), period, lease.getStartOn(), end)));
		if (!lease.isMaintenanceIncluded() && maintenance != null && maintenance.signum() > 0) {
			lines.add(InvoiceLine.of(ChargeType.MAINTENANCE, "Maintenance for " + label + suffix,
					BillingRules.proratedRent(maintenance, lease.getProrationRule(), period, lease.getStartOn(), end)));
		}

		LocalDate dueOn = BillingRules.dueDate(period, lease.getDueDay());
		if (lease.getStartOn().isAfter(dueOn)) {
			dueOn = lease.getStartOn();
		}
		Invoice invoice = newInvoice(lease, InvoiceKind.RENT_RUN, dueOn);
		invoice.setRunKey(runKey);
		invoice.setPeriodStart(period.atDay(1));
		invoice.setPeriodEnd(period.atEndOfMonth());
		saveWithLines(invoice, lines);
		auditService.record("invoice.issued", "Invoice", invoice.getId(), null, snapshot(invoice));
		events.publishEvent(new MoneyEvents.InvoiceIssued(invoice.getId()));
		allocationService.applyCredit(lease.getId());
		return invoice;
	}

	// ---- Ad-hoc charges, waivers, voids -------------------------------

	@Transactional
	public Invoice createAdhoc(UUID propertyId, UUID leaseId, BillingDtos.AdhocInvoiceRequest request,
			UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		if (lease.getStatus() == LeaseStatus.DRAFT || lease.getStatus() == LeaseStatus.CANCELLED
				|| lease.getStatus() == LeaseStatus.PENDING_SIGNATURE) {
			throw ApiException.conflict("LEASE_NOT_BILLABLE", "Charges can only be raised on a signed lease");
		}
		if (request.lines() == null || request.lines().isEmpty()) {
			throw ApiException.badRequest("CHARGES_REQUIRED", "Add at least one charge");
		}
		List<InvoiceLine> lines = new ArrayList<>();
		for (BillingDtos.ChargeRequest charge : request.lines()) {
			if (charge.amount() == null || charge.amount().signum() <= 0) {
				throw ApiException.badRequest("INVALID_CHARGE_AMOUNT", "Charge amounts must be positive");
			}
			boolean blank = charge.description() == null || charge.description().isBlank();
			if (charge.chargeType() == ChargeType.MISCELLANEOUS && blank) {
				throw ApiException.badRequest("CHARGE_REASON_REQUIRED",
						"Miscellaneous charges need a description");
			}
			lines.add(InvoiceLine.of(charge.chargeType(),
					blank ? defaultDescription(charge.chargeType()) : charge.description().trim(), charge.amount()));
		}
		LocalDate dueOn = request.dueOn() == null ? LocalDate.now() : request.dueOn();
		Invoice invoice = newInvoice(lease, InvoiceKind.ADHOC, dueOn);
		saveWithLines(invoice, lines);
		auditService.record("invoice.issued", "Invoice", invoice.getId(), null, snapshot(invoice));
		events.publishEvent(new MoneyEvents.InvoiceIssued(invoice.getId()));
		allocationService.applyCredit(lease.getId());
		return invoice;
	}

	/** Move-out deductions billed against the deposit. The caller has authorized the lease. */
	@Transactional
	public Invoice chargeDeductions(Lease lease, List<InvoiceLine> lines) {
		Invoice invoice = newInvoice(lease, InvoiceKind.ADHOC, LocalDate.now());
		saveWithLines(invoice, lines);
		auditService.record("invoice.issued", "Invoice", invoice.getId(), null, snapshot(invoice));
		events.publishEvent(new MoneyEvents.InvoiceIssued(invoice.getId()));
		return invoice;
	}

	/** Raise an NSF/return fee after a bounced cheque. Not scoped through the caller. */
	@Transactional
	public Invoice chargeBounceFee(Lease lease, BigDecimal fee, String receiptNo) {
		Invoice invoice = newInvoice(lease, InvoiceKind.ADHOC, LocalDate.now());
		saveWithLines(invoice, List.of(InvoiceLine.of(ChargeType.NSF_FEE,
				"Cheque return charge for receipt " + receiptNo, fee)));
		auditService.record("invoice.issued", "Invoice", invoice.getId(), null, snapshot(invoice));
		events.publishEvent(new MoneyEvents.InvoiceIssued(invoice.getId()));
		return invoice;
	}

	@Transactional
	public Invoice waive(UUID propertyId, UUID invoiceId, UUID lineId, BillingDtos.WaiveRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Invoice invoice = require(propertyId, invoiceId);
		if (!invoice.isCollectible()) {
			throw ApiException.conflict("INVOICE_NOT_COLLECTIBLE", "Only open invoices can be waived");
		}
		if (request.reason() == null || request.reason().isBlank()) {
			throw ApiException.badRequest("WAIVER_REASON_REQUIRED", "A waiver needs a reason");
		}
		InvoiceLine line = lineRepository.findByIdAndInvoiceId(lineId, invoiceId)
				.orElseThrow(() -> ApiException.notFound("INVOICE_LINE_NOT_FOUND", "Invoice line not found"));
		BigDecimal amount = Money.round(request.amount());
		if (amount.signum() <= 0 || amount.compareTo(line.netAmount()) > 0) {
			throw ApiException.badRequest("INVALID_WAIVER_AMOUNT",
					"The waiver must be positive and no more than the charge");
		}
		if (amount.compareTo(invoice.balance()) > 0) {
			throw ApiException.badRequest("WAIVER_EXCEEDS_BALANCE",
					"Paid amounts cannot be waived; reverse the receipt instead");
		}
		Map<String, Object> before = snapshot(invoice);
		line.setWaivedAmount(line.getWaivedAmount().add(amount));
		line.setWaiverReason(request.reason().trim());
		line.setWaivedBy(principal.id());
		lineRepository.save(line);
		invoice.recalculate(lineRepository.findAllByInvoiceIdOrderByCreatedAtAsc(invoiceId));
		invoiceRepository.save(invoice);
		Map<String, Object> after = new java.util.LinkedHashMap<>(snapshot(invoice));
		after.put("lineId", line.getId().toString());
		after.put("chargeType", line.getChargeType().name());
		after.put("waived", amount);
		after.put("reason", line.getWaiverReason());
		auditService.record("invoice.line_waived", "Invoice", invoice.getId(), before, after);
		events.publishEvent(new MoneyEvents.InvoiceLineWaived(invoice.getId(), line.getId(), amount));
		return invoice;
	}

	@Transactional
	public Invoice voidInvoice(UUID propertyId, UUID invoiceId, String reason, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Invoice invoice = require(propertyId, invoiceId);
		if (invoice.getStatus() == InvoiceStatus.VOID) {
			return invoice;
		}
		if (invoice.getAmountPaid().signum() > 0) {
			throw ApiException.conflict("INVOICE_HAS_PAYMENTS",
					"Reverse the receipts applied to this invoice before voiding it");
		}
		Map<String, Object> before = snapshot(invoice);
		invoice.setStatus(InvoiceStatus.VOID);
		invoice.setVoidReason(reason);
		invoice.setRunKey(null);
		invoiceRepository.save(invoice);
		auditService.record("invoice.voided", "Invoice", invoice.getId(), before, snapshot(invoice));
		events.publishEvent(new MoneyEvents.InvoiceVoided(invoice.getId()));
		return invoice;
	}

	// ---- Late fees -----------------------------------------------------

	/**
	 * Adds one late-fee line to each rent invoice that is past due plus grace on {@code asOf}.
	 * One fee per invoice is the cap; re-running the job is a no-op for invoices already charged.
	 */
	@Transactional
	public BillingDtos.LateFeeRunResponse applyLateFees(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate date = asOf == null ? LocalDate.now() : asOf;
		List<Invoice> charged = new ArrayList<>();
		for (Invoice invoice : invoiceRepository.findAllByPropertyIdAndStatusIn(propertyId,
				AllocationService.COLLECTIBLE)) {
			if (invoice.getKind() != InvoiceKind.RENT_RUN
					|| lineRepository.existsByInvoiceIdAndChargeType(invoice.getId(), ChargeType.LATE_FEE)) {
				continue;
			}
			Lease lease = leaseRepository.findById(invoice.getLeaseId()).orElse(null);
			if (lease == null || !BillingRules.isLate(invoice.getDueOn(), lease.getGraceDays(), date)) {
				continue;
			}
			BigDecimal fee = BillingRules.lateFee(invoice.balance(), lease.getLateFeeFlat(), lease.getLateFeePct());
			if (fee.signum() <= 0) {
				continue;
			}
			Map<String, Object> before = snapshot(invoice);
			InvoiceLine line = InvoiceLine.of(ChargeType.LATE_FEE,
					"Late fee (due " + invoice.getDueOn() + ", grace " + lease.getGraceDays() + " days)", fee);
			line.setInvoiceId(invoice.getId());
			lineRepository.save(line);
			invoice.recalculate(lineRepository.findAllByInvoiceIdOrderByCreatedAtAsc(invoice.getId()));
			invoiceRepository.save(invoice);
			auditService.record("invoice.late_fee_applied", "Invoice", invoice.getId(), before, snapshot(invoice));
			events.publishEvent(new MoneyEvents.InvoiceLineAdded(invoice.getId(), line.getId()));
			charged.add(invoice);
		}
		return new BillingDtos.LateFeeRunResponse(date, charged.size(),
				charged.stream().map(BillingDtos.InvoiceResponse::from).toList());
	}

	// ---- Helpers -------------------------------------------------------

	@Transactional(readOnly = true)
	public Invoice require(UUID propertyId, UUID invoiceId) {
		return invoiceRepository.findByIdAndPropertyId(invoiceId, propertyId)
				.orElseThrow(() -> ApiException.notFound("INVOICE_NOT_FOUND", "Invoice not found"));
	}

	private Invoice newInvoice(Lease lease, InvoiceKind kind, LocalDate dueOn) {
		LocalDate today = LocalDate.now();
		Invoice invoice = new Invoice();
		invoice.setId(UUID.randomUUID());
		invoice.setPropertyId(lease.getPropertyId());
		invoice.setLeaseId(lease.getId());
		invoice.setUnitId(lease.getUnitId());
		invoice.setKind(kind);
		invoice.setIssuedOn(today);
		invoice.setDueOn(dueOn);
		invoice.setInvoiceNo(numberSequenceService.next("INV", today));
		return invoice;
	}

	private void saveWithLines(Invoice invoice, List<InvoiceLine> lines) {
		invoice.recalculate(lines);
		invoiceRepository.save(invoice);
		for (InvoiceLine line : lines) {
			line.setInvoiceId(invoice.getId());
			lineRepository.save(line);
		}
	}

	private YearMonth parsePeriod(String value) {
		try {
			return YearMonth.parse(value);
		} catch (DateTimeParseException | NullPointerException ex) {
			throw ApiException.badRequest("INVALID_PERIOD", "Period must be in YYYY-MM format");
		}
	}

	private String defaultDescription(ChargeType type) {
		return switch (type) {
			case RENT -> "Rent";
			case MAINTENANCE -> "Maintenance";
			case ELECTRICITY -> "Electricity charges";
			case WATER -> "Water charges";
			case UTILITIES -> "Utility charges";
			case DAMAGE -> "Damage repair";
			case CLEANING -> "Cleaning";
			case LATE_FEE -> "Late fee";
			case NSF_FEE -> "Cheque return charge";
			case MISCELLANEOUS -> "Miscellaneous";
		};
	}

	private Map<String, Object> snapshot(Invoice invoice) {
		return AuditService.snapshot(
				"invoiceNo", invoice.getInvoiceNo(),
				"leaseId", invoice.getLeaseId(),
				"kind", invoice.getKind().name(),
				"status", invoice.getStatus().name(),
				"dueOn", invoice.getDueOn(),
				"total", invoice.getTotal(),
				"amountPaid", invoice.getAmountPaid());
	}
}
