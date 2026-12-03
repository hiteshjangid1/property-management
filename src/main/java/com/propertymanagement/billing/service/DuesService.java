package com.propertymanagement.billing.service;

import com.propertymanagement.billing.domain.BillingRules;
import com.propertymanagement.billing.domain.ChargeType;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceLine;
import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.InvoiceLineRepository;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.repository.ReceiptRepository;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.PartyRole;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.PersonRepository;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DuesService {

	private static final List<String> BUCKETS = List.of("0-30", "31-60", "61-90", "90+");

	private final InvoiceRepository invoiceRepository;
	private final InvoiceLineRepository lineRepository;
	private final ReceiptRepository receiptRepository;
	private final AllocationService allocationService;
	private final UnitRepository unitRepository;
	private final LeasePartyRepository partyRepository;
	private final PersonRepository personRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;

	public DuesService(InvoiceRepository invoiceRepository, InvoiceLineRepository lineRepository,
			ReceiptRepository receiptRepository, AllocationService allocationService, UnitRepository unitRepository,
			LeasePartyRepository partyRepository, PersonRepository personRepository,
			PropertyService propertyService, AccessService accessService) {
		this.invoiceRepository = invoiceRepository;
		this.lineRepository = lineRepository;
		this.receiptRepository = receiptRepository;
		this.allocationService = allocationService;
		this.unitRepository = unitRepository;
		this.partyRepository = partyRepository;
		this.personRepository = personRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
	}

	@Transactional(readOnly = true)
	public BillingDtos.DuesResponse dues(UUID leaseId, LocalDate asOf) {
		LocalDate date = asOf == null ? LocalDate.now() : asOf;
		List<Invoice> open = invoiceRepository.findAllByLeaseIdAndStatusInOrderByDueOnAscCreatedAtAsc(
				leaseId, AllocationService.COLLECTIBLE);
		BigDecimal total = open.stream().map(Invoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal overdue = open.stream()
				.filter(invoice -> invoice.getDueOn().isBefore(date))
				.map(Invoice::balance)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		return new BillingDtos.DuesResponse(leaseId, total, overdue, allocationService.creditFor(leaseId),
				open.stream().map(BillingDtos.InvoiceResponse::from).toList());
	}

	@Transactional(readOnly = true)
	public BillingDtos.DelinquencyResponse delinquency(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate date = asOf == null ? LocalDate.now() : asOf;

		Map<UUID, List<Invoice>> byLease = invoiceRepository
				.findAllByPropertyIdAndStatusIn(propertyId, AllocationService.COLLECTIBLE).stream()
				.filter(invoice -> invoice.getDueOn().isBefore(date))
				.collect(Collectors.groupingBy(Invoice::getLeaseId, LinkedHashMap::new, Collectors.toList()));

		Map<UUID, String> unitLabels = new LinkedHashMap<>();
		for (Unit unit : unitRepository.findAllById(byLease.values().stream()
				.map(list -> list.get(0).getUnitId()).distinct().toList())) {
			unitLabels.put(unit.getId(), unit.getLabel());
		}

		Map<String, BigDecimal> totals = emptyBuckets();
		List<BillingDtos.DelinquencyRow> rows = new ArrayList<>();
		for (Map.Entry<UUID, List<Invoice>> entry : byLease.entrySet()) {
			Map<String, BigDecimal> buckets = emptyBuckets();
			BigDecimal outstanding = BigDecimal.ZERO;
			LocalDate oldest = null;
			for (Invoice invoice : entry.getValue()) {
				String bucket = BillingRules.agingBucket(invoice.getDueOn(), date);
				buckets.merge(bucket, invoice.balance(), BigDecimal::add);
				totals.merge(bucket, invoice.balance(), BigDecimal::add);
				outstanding = outstanding.add(invoice.balance());
				if (oldest == null || invoice.getDueOn().isBefore(oldest)) {
					oldest = invoice.getDueOn();
				}
			}
			UUID unitId = entry.getValue().get(0).getUnitId();
			rows.add(new BillingDtos.DelinquencyRow(entry.getKey(), unitId, unitLabels.get(unitId),
					primaryTenant(entry.getKey()), outstanding, buckets, oldest,
					allocationService.creditFor(entry.getKey())));
		}
		rows.sort(Comparator.comparing(BillingDtos.DelinquencyRow::outstanding).reversed());
		BigDecimal grand = rows.stream().map(BillingDtos.DelinquencyRow::outstanding)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		return new BillingDtos.DelinquencyResponse(date, grand, totals, rows);
	}

	/** Annual rent summary for a financial year, the statement tenants submit for HRA. */
	@Transactional(readOnly = true)
	public BillingDtos.RentSummaryResponse rentSummary(UUID leaseId, Integer fyStartYear) {
		int startYear = fyStartYear == null
				? Integer.parseInt(BillingRules.financialYear(LocalDate.now(), 4).substring(0, 4))
				: fyStartYear;
		if (startYear < 2000 || startYear > 2100) {
			throw ApiException.badRequest("INVALID_FINANCIAL_YEAR", "Choose a financial year such as 2026");
		}
		LocalDate from = BillingRules.financialYearStart(startYear, 4);
		LocalDate to = from.plusYears(1).minusDays(1);

		List<Receipt> receipts = receiptRepository.findAllByLeaseIdOrderByReceivedOnDescCreatedAtDesc(leaseId)
				.stream()
				.filter(receipt -> receipt.getStatus() == ReceiptStatus.CLEARED)
				.filter(receipt -> !receipt.getReceivedOn().isBefore(from) && !receipt.getReceivedOn().isAfter(to))
				.toList();
		BigDecimal paid = receipts.stream().map(Receipt::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

		List<Invoice> invoices = invoiceRepository.findAllByLeaseIdOrderByDueOnDesc(leaseId).stream()
				.filter(invoice -> invoice.getStatus() != InvoiceStatus.VOID)
				.filter(invoice -> invoice.getPeriodStart() != null
						&& !invoice.getPeriodStart().isBefore(from) && !invoice.getPeriodStart().isAfter(to))
				.toList();
		BigDecimal rent = invoices.isEmpty() ? BigDecimal.ZERO
				: lineRepository.findAllByInvoiceIdIn(invoices.stream().map(Invoice::getId).toList()).stream()
						.filter(line -> line.getChargeType() == ChargeType.RENT)
						.map(InvoiceLine::netAmount)
						.reduce(BigDecimal.ZERO, BigDecimal::add);

		String label = startYear + "-" + String.format("%02d", (startYear + 1) % 100);
		return new BillingDtos.RentSummaryResponse(leaseId, label, from, to, rent, paid,
				receipts.stream().map(BillingDtos.ReceiptResponse::from).toList());
	}

	private String primaryTenant(UUID leaseId) {
		return partyRepository.findAllByLeaseIdAndPartyRoleIn(leaseId, List.of(PartyRole.PRIMARY_TENANT)).stream()
				.findFirst()
				.map(LeaseParty::getPersonId)
				.flatMap(personRepository::findById)
				.map(Person::getFullName)
				.orElse(null);
	}

	private Map<String, BigDecimal> emptyBuckets() {
		Map<String, BigDecimal> buckets = new LinkedHashMap<>();
		BUCKETS.forEach(bucket -> buckets.put(bucket, BigDecimal.ZERO));
		return buckets;
	}
}
