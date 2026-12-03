package com.propertymanagement.ledger.service;

import com.propertymanagement.billing.domain.BillingRules;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.domain.PaymentMethod;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.repository.ReceiptRepository;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.domain.AccountType;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.repository.LedgerAccountRepository;
import com.propertymanagement.ledger.web.dto.ReportDtos;
import com.propertymanagement.lease.domain.Deposit;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseAmendment;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.LeaseTerms;
import com.propertymanagement.lease.domain.PartyRole;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.repository.DepositRepository;
import com.propertymanagement.lease.repository.LeaseAmendmentRepository;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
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
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Operational and accounting reports computed from the billing, lease and ledger tables. */
@Service
public class ReportsService {

	private static final List<InvoiceStatus> COLLECTIBLE = List.of(InvoiceStatus.OPEN, InvoiceStatus.PARTIALLY_PAID);
	private static final LocalDate EARLIEST = LocalDate.of(1970, 1, 1);

	private final LeaseRepository leaseRepository;
	private final LeasePartyRepository partyRepository;
	private final PersonRepository personRepository;
	private final UnitRepository unitRepository;
	private final DepositRepository depositRepository;
	private final InvoiceRepository invoiceRepository;
	private final ReceiptRepository receiptRepository;
	private final LeaseAmendmentRepository amendmentRepository;
	private final LedgerService ledgerService;
	private final LedgerAccountRepository accountRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;

	public ReportsService(LeaseRepository leaseRepository, LeasePartyRepository partyRepository,
			PersonRepository personRepository, UnitRepository unitRepository, DepositRepository depositRepository,
			InvoiceRepository invoiceRepository, ReceiptRepository receiptRepository,
			LeaseAmendmentRepository amendmentRepository, LedgerService ledgerService,
			LedgerAccountRepository accountRepository, PropertyService propertyService,
			AccessService accessService) {
		this.leaseRepository = leaseRepository;
		this.partyRepository = partyRepository;
		this.personRepository = personRepository;
		this.unitRepository = unitRepository;
		this.depositRepository = depositRepository;
		this.invoiceRepository = invoiceRepository;
		this.receiptRepository = receiptRepository;
		this.amendmentRepository = amendmentRepository;
		this.ledgerService = ledgerService;
		this.accountRepository = accountRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
	}

	@Transactional(readOnly = true)
	public ReportDtos.RentRollResponse rentRoll(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate date = asOf == null ? LocalDate.now() : asOf;
		Map<UUID, String> units = unitLabels(propertyId);
		Map<UUID, BigDecimal> balances = invoiceBalances(propertyId);
		Map<UUID, BigDecimal> credits = receiptCredits(propertyId);
		List<ReportDtos.RentRollRow> rows = new ArrayList<>();
		BigDecimal totalRent = BigDecimal.ZERO;
		BigDecimal totalMaintenance = BigDecimal.ZERO;
		BigDecimal totalBalance = BigDecimal.ZERO;
		BigDecimal totalCredit = BigDecimal.ZERO;
		for (Lease lease : leaseRepository.findAllByPropertyId(propertyId)) {
			if (!lease.isOccupying() || lease.getStartOn().isAfter(date) || lease.billingEnd().isBefore(date)) {
				continue;
			}
			List<LeaseAmendment> history = amendmentRepository
					.findAllByLeaseIdOrderByEffectiveOnAscCreatedAtAsc(lease.getId());
			BigDecimal rent = LeaseTerms.rentOn(lease, history, date);
			BigDecimal maintenance = lease.isMaintenanceIncluded() ? BigDecimal.ZERO
					: LeaseTerms.maintenanceOn(lease, history, date);
			BigDecimal balance = balances.getOrDefault(lease.getId(), BigDecimal.ZERO);
			BigDecimal credit = credits.getOrDefault(lease.getId(), BigDecimal.ZERO);
			rows.add(new ReportDtos.RentRollRow(lease.getId(), units.get(lease.getUnitId()),
					tenantName(lease.getId()), lease.getStatus(), lease.getStartOn(), lease.getEndOn(),
					rent, maintenance, balance, credit));
			totalRent = totalRent.add(rent);
			totalMaintenance = totalMaintenance.add(maintenance);
			totalBalance = totalBalance.add(balance);
			totalCredit = totalCredit.add(credit);
		}
		rows.sort(Comparator.comparing(ReportDtos.RentRollRow::unitLabel,
				Comparator.nullsLast(Comparator.naturalOrder())));
		return new ReportDtos.RentRollResponse(date, propertyId, rows, totalRent, totalMaintenance,
				totalBalance, totalCredit);
	}

	@Transactional(readOnly = true)
	public ReportDtos.DepositRegisterResponse depositRegister(UUID propertyId, LocalDate asOf,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate date = asOf == null ? LocalDate.now() : asOf;
		Map<UUID, Lease> leases = leaseRepository.findAllByPropertyId(propertyId).stream()
				.collect(Collectors.toMap(Lease::getId, Function.identity()));
		Map<UUID, String> units = unitLabels(propertyId);
		List<Deposit> deposits = leases.isEmpty() ? List.of()
				: depositRepository.findAllByLeaseIdIn(new ArrayList<>(leases.keySet()));
		List<ReportDtos.DepositRow> rows = new ArrayList<>();
		BigDecimal held = BigDecimal.ZERO;
		BigDecimal deductions = BigDecimal.ZERO;
		BigDecimal refunded = BigDecimal.ZERO;
		for (Deposit deposit : deposits) {
			Lease lease = leases.get(deposit.getLeaseId());
			rows.add(new ReportDtos.DepositRow(deposit.getId(), deposit.getLeaseId(),
					lease == null ? null : units.get(lease.getUnitId()), tenantName(deposit.getLeaseId()),
					deposit.getAmountHeld(), deposit.getDeductionsTotal(), deposit.getRefundAmount(),
					deposit.getStatus(), deposit.getReceivedOn(), deposit.getRefundedOn(), deposit.getReference()));
			held = held.add(deposit.getAmountHeld());
			deductions = deductions.add(deposit.getDeductionsTotal());
			refunded = refunded.add(deposit.getRefundAmount() == null ? BigDecimal.ZERO : deposit.getRefundAmount());
		}
		return new ReportDtos.DepositRegisterResponse(date, propertyId, rows, held, deductions, refunded);
	}

	@Transactional(readOnly = true)
	public ReportDtos.AgingResponse aging(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate date = asOf == null ? LocalDate.now() : asOf;
		Map<UUID, Lease> leases = leaseRepository.findAllByPropertyId(propertyId).stream()
				.collect(Collectors.toMap(Lease::getId, Function.identity()));
		Map<UUID, String> units = unitLabels(propertyId);
		Map<String, BigDecimal> buckets = new LinkedHashMap<>();
		for (String bucket : List.of("0-30", "31-60", "61-90", "90+")) {
			buckets.put(bucket, BigDecimal.ZERO);
		}
		BigDecimal total = BigDecimal.ZERO;
		List<ReportDtos.AgingRow> rows = new ArrayList<>();
		for (Invoice invoice : invoiceRepository.findAllByPropertyIdAndStatusIn(propertyId, COLLECTIBLE)) {
			BigDecimal balance = invoice.balance();
			if (balance.signum() <= 0) {
				continue;
			}
			long days = Math.max(0, ChronoUnit.DAYS.between(invoice.getDueOn(), date));
			String bucket = BillingRules.agingBucket(invoice.getDueOn(), date);
			buckets.merge(bucket, balance, BigDecimal::add);
			total = total.add(balance);
			Lease lease = leases.get(invoice.getLeaseId());
			rows.add(new ReportDtos.AgingRow(invoice.getId(), invoice.getInvoiceNo(), invoice.getLeaseId(),
					lease == null ? null : units.get(lease.getUnitId()), tenantName(invoice.getLeaseId()),
					invoice.getDueOn(), days, bucket, invoice.getTotal(), invoice.getAmountPaid(), balance));
		}
		rows.sort(Comparator.comparing(ReportDtos.AgingRow::dueOn));
		return new ReportDtos.AgingResponse(date, propertyId, buckets, total, rows);
	}

	@Transactional(readOnly = true)
	public ReportDtos.CashBookResponse cashBook(UUID propertyId, LocalDate from, LocalDate to,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate start = from == null ? YearMonth.now().atDay(1) : from;
		LocalDate end = to == null ? LocalDate.now() : to;
		if (start.isAfter(end)) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "The start date must be on or before the end date");
		}
		List<LedgerAccount> accounts = accountRepository.findAllByOrderByCodeAsc();
		Map<UUID, LedgerAccount> accountById = accounts.stream()
				.collect(Collectors.toMap(LedgerAccount::getId, Function.identity()));
		List<LedgerAccount> cashAccounts = accounts.stream()
				.filter(account -> PostingRules.isCashOrBank(account.getCode())).toList();
		List<UUID> cashIds = cashAccounts.stream().map(LedgerAccount::getId).toList();

		BigDecimal opening = BigDecimal.ZERO;
		List<JournalEntry> before = ledgerService.entries(EARLIEST, start.minusDays(1), propertyId);
		for (JournalLine line : ledgerService.linesFor(before)) {
			if (cashIds.contains(line.getAccountId())) {
				opening = opening.add(line.getDebit().subtract(line.getCredit()));
			}
		}

		List<JournalEntry> entries = ledgerService.entries(start, end, propertyId);
		Map<UUID, JournalEntry> entryById = entries.stream()
				.collect(Collectors.toMap(JournalEntry::getId, Function.identity()));
		List<JournalLine> lines = ledgerService.linesFor(entries).stream()
				.filter(line -> cashIds.contains(line.getAccountId()))
				.sorted(Comparator.comparing((JournalLine line) -> entryById.get(line.getEntryId()).getEntryDate())
						.thenComparing(line -> entryById.get(line.getEntryId()).getCreatedAt()))
				.toList();
		BigDecimal running = opening;
		BigDecimal totalIn = BigDecimal.ZERO;
		BigDecimal totalOut = BigDecimal.ZERO;
		List<ReportDtos.CashBookRow> rows = new ArrayList<>();
		for (JournalLine line : lines) {
			JournalEntry entry = entryById.get(line.getEntryId());
			LedgerAccount account = accountById.get(line.getAccountId());
			running = running.add(line.getDebit().subtract(line.getCredit()));
			totalIn = totalIn.add(line.getDebit());
			totalOut = totalOut.add(line.getCredit());
			rows.add(new ReportDtos.CashBookRow(entry.getEntryNo(), entry.getEntryDate(), account.getCode(),
					account.getName(), line.getDescription() == null ? entry.getMemo() : line.getDescription(),
					line.getDebit(), line.getCredit(), running));
		}
		return new ReportDtos.CashBookResponse(start, end, propertyId, opening, totalIn, totalOut, running, rows);
	}

	@Transactional(readOnly = true)
	public ReportDtos.FySummaryResponse fySummary(UUID propertyId, String fy, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		FyRange range = fyRange(fy);
		List<JournalEntry> entries = ledgerService.entries(range.from(), range.to(), propertyId);
		List<JournalLine> lines = ledgerService.linesFor(entries);
		Map<UUID, LedgerAccount> accounts = accountRepository.findAllByOrderByCodeAsc().stream()
				.collect(Collectors.toMap(LedgerAccount::getId, Function.identity()));

		Map<UUID, BigDecimal> incomeByAccount = new HashMap<>();
		for (JournalLine line : lines) {
			LedgerAccount account = accounts.get(line.getAccountId());
			if (account != null && account.getType() == AccountType.INCOME) {
				incomeByAccount.merge(account.getId(), line.getCredit().subtract(line.getDebit()),
						BigDecimal::add);
			}
		}
		List<ReportDtos.IncomeLine> income = incomeByAccount.entrySet().stream()
				.map(entry -> new ReportDtos.IncomeLine(accounts.get(entry.getKey()).getCode(),
						accounts.get(entry.getKey()).getName(), entry.getValue()))
				.sorted(Comparator.comparing(ReportDtos.IncomeLine::accountCode))
				.toList();
		BigDecimal totalIncome = income.stream().map(ReportDtos.IncomeLine::amount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		Map<String, BigDecimal> receiptsByMethod = new LinkedHashMap<>();
		BigDecimal totalReceipts = BigDecimal.ZERO;
		for (Receipt receipt : receiptRepository.findAllByPropertyIdAndStatusAndReceivedOnBetween(propertyId,
				ReceiptStatus.CLEARED, range.from(), range.to())) {
			receiptsByMethod.merge(receipt.getMethod().name(), receipt.getAmount(), BigDecimal::add);
			totalReceipts = totalReceipts.add(receipt.getAmount());
		}

		Map<UUID, Lease> leases = leaseRepository.findAllByPropertyId(propertyId).stream()
				.collect(Collectors.toMap(Lease::getId, Function.identity()));
		List<Deposit> deposits = leases.isEmpty() ? List.of()
				: depositRepository.findAllByLeaseIdIn(new ArrayList<>(leases.keySet()));
		BigDecimal depositsReceived = deposits.stream()
				.filter(deposit -> !deposit.getReceivedOn().isBefore(range.from())
						&& !deposit.getReceivedOn().isAfter(range.to()))
				.map(Deposit::getAmountHeld)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal depositsRefunded = deposits.stream()
				.filter(deposit -> deposit.getRefundedOn() != null
						&& !deposit.getRefundedOn().isBefore(range.from())
						&& !deposit.getRefundedOn().isAfter(range.to()))
				.map(deposit -> deposit.getRefundAmount() == null ? BigDecimal.ZERO : deposit.getRefundAmount())
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		return new ReportDtos.FySummaryResponse(range.label(), range.from(), range.to(), propertyId, income,
				totalIncome, receiptsByMethod, totalReceipts, depositsReceived, depositsRefunded,
				ledgerService.balance(AccountCodes.GST_PAYABLE, EARLIEST, range.to(), propertyId),
				ledgerService.balance(AccountCodes.TDS_RECEIVABLE, EARLIEST, range.to(), propertyId),
				ledgerService.balance(AccountCodes.TENANT_RECEIVABLE, EARLIEST, range.to(), propertyId),
				ledgerService.balance(AccountCodes.MANAGEMENT_FEE_INCOME, range.from(), range.to(), propertyId));
	}

	@Transactional(readOnly = true)
	public ReportDtos.TdsRegisterResponse tdsRegister(UUID propertyId, String fy, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		FyRange range = fyRange(fy);
		Map<UUID, Lease> leases = leaseRepository.findAllByPropertyId(propertyId).stream()
				.collect(Collectors.toMap(Lease::getId, Function.identity()));
		Map<UUID, String> units = unitLabels(propertyId);
		List<Receipt> receipts = receiptRepository.findAllByPropertyIdAndMethodAndStatusAndReceivedOnBetween(
				propertyId, PaymentMethod.TDS_CERTIFICATE, ReceiptStatus.CLEARED, range.from(), range.to());
		BigDecimal total = BigDecimal.ZERO;
		List<ReportDtos.TdsRow> rows = new ArrayList<>();
		for (Receipt receipt : receipts) {
			Lease lease = leases.get(receipt.getLeaseId());
			rows.add(new ReportDtos.TdsRow(receipt.getReceiptNo(), receipt.getLeaseId(),
					lease == null ? null : units.get(lease.getUnitId()), tenantName(receipt.getLeaseId()),
					receipt.getReceivedOn(), receipt.getAmount(), receipt.getReference()));
			total = total.add(receipt.getAmount());
		}
		return new ReportDtos.TdsRegisterResponse(range.label(), range.from(), range.to(), propertyId, rows, total);
	}

	// ---- Helpers -------------------------------------------------------

	private Map<UUID, String> unitLabels(UUID propertyId) {
		return unitRepository.findAllByPropertyIdOrderByLabelAsc(propertyId).stream()
				.collect(Collectors.toMap(Unit::getId, Unit::getLabel));
	}

	private Map<UUID, BigDecimal> invoiceBalances(UUID propertyId) {
		Map<UUID, BigDecimal> balances = new HashMap<>();
		for (Invoice invoice : invoiceRepository.findAllByPropertyIdAndStatusIn(propertyId, COLLECTIBLE)) {
			balances.merge(invoice.getLeaseId(), invoice.balance(), BigDecimal::add);
		}
		return balances;
	}

	private Map<UUID, BigDecimal> receiptCredits(UUID propertyId) {
		Map<UUID, BigDecimal> credits = new HashMap<>();
		for (Receipt receipt : receiptRepository.findAllByPropertyIdAndStatusAndUnappliedAmountGreaterThan(
				propertyId, ReceiptStatus.CLEARED, BigDecimal.ZERO)) {
			credits.merge(receipt.getLeaseId(), receipt.getUnappliedAmount(), BigDecimal::add);
		}
		return credits;
	}

	private String tenantName(UUID leaseId) {
		List<LeaseParty> parties = partyRepository.findAllByLeaseIdAndPartyRoleIn(leaseId,
				List.of(PartyRole.PRIMARY_TENANT, PartyRole.CO_TENANT));
		return parties.stream()
				.findFirst()
				.flatMap(party -> personRepository.findById(party.getPersonId()))
				.map(Person::getFullName)
				.orElse(null);
	}

	private FyRange fyRange(String fy) {
		int startYear;
		if (fy == null || fy.isBlank()) {
			LocalDate today = LocalDate.now();
			startYear = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
		} else {
			String trimmed = fy.trim();
			try {
				if (trimmed.length() < 4) {
					throw new NumberFormatException();
				}
				startYear = Integer.parseInt(trimmed.substring(0, 4));
			} catch (NumberFormatException ex) {
				throw ApiException.badRequest("INVALID_FINANCIAL_YEAR",
						"Financial year must look like 2026-27");
			}
		}
		String label = startYear + "-" + String.format("%02d", (startYear + 1) % 100);
		return new FyRange(label, LocalDate.of(startYear, 4, 1), LocalDate.of(startYear + 1, 3, 31));
	}

	private record FyRange(String label, LocalDate from, LocalDate to) {
	}
}
