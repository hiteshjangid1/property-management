package com.propertymanagement.owner.service;

import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.domain.AccountType;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.service.LedgerService;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.owner.domain.ExpenseApprovalStatus;
import com.propertymanagement.owner.domain.OwnerStatement;
import com.propertymanagement.owner.domain.StatementStatus;
import com.propertymanagement.owner.repository.OwnerStatementRepository;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.domain.OwnerStatus;
import com.propertymanagement.portfolio.domain.Ownership;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.OwnershipRepository;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Owner self-service. Access is derived from the owner record linked to the signed-in user. */
@Service
public class OwnerPortalService {

	private static final BigDecimal HUNDRED = new BigDecimal("100");
	private static final List<InvoiceStatus> COLLECTIBLE = List.of(InvoiceStatus.OPEN,
			InvoiceStatus.PARTIALLY_PAID);

	private final OwnerRepository ownerRepository;
	private final OwnershipRepository ownershipRepository;
	private final PropertyRepository propertyRepository;
	private final UnitRepository unitRepository;
	private final LeaseRepository leaseRepository;
	private final InvoiceRepository invoiceRepository;
	private final OwnerStatementRepository statementRepository;
	private final OwnerStatementService statementService;
	private final OwnerPayoutService payoutService;
	private final ExpenseApprovalService expenseApprovalService;
	private final LedgerService ledgerService;

	public OwnerPortalService(OwnerRepository ownerRepository, OwnershipRepository ownershipRepository,
			PropertyRepository propertyRepository, UnitRepository unitRepository,
			LeaseRepository leaseRepository, InvoiceRepository invoiceRepository,
			OwnerStatementRepository statementRepository, OwnerStatementService statementService,
			OwnerPayoutService payoutService, ExpenseApprovalService expenseApprovalService,
			LedgerService ledgerService) {
		this.ownerRepository = ownerRepository;
		this.ownershipRepository = ownershipRepository;
		this.propertyRepository = propertyRepository;
		this.unitRepository = unitRepository;
		this.leaseRepository = leaseRepository;
		this.invoiceRepository = invoiceRepository;
		this.statementRepository = statementRepository;
		this.statementService = statementService;
		this.payoutService = payoutService;
		this.expenseApprovalService = expenseApprovalService;
		this.ledgerService = ledgerService;
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.PortfolioResponse portfolio(UserPrincipal principal) {
		Owner owner = requireOwner(principal.id());
		LocalDate today = LocalDate.now();
		YearMonth month = YearMonth.from(today);
		LocalDate monthStart = month.atDay(1);
		LocalDate monthEnd = month.atEndOfMonth();

		List<Ownership> active = ownershipRepository.findAllByOwnerIdOrderByEffectiveFromAsc(owner.getId())
				.stream().filter(share -> share.isActiveOn(today)).toList();
		Map<UUID, List<Ownership>> byProperty = active.stream()
				.collect(Collectors.groupingBy(Ownership::getPropertyId, LinkedHashMap::new,
						Collectors.toList()));

		List<OwnerPortalDtos.PortfolioProperty> properties = new ArrayList<>();
		BigDecimal totalIncome = BigDecimal.ZERO;
		BigDecimal totalExpenses = BigDecimal.ZERO;
		BigDecimal totalReceivable = BigDecimal.ZERO;
		int totalPending = 0;
		for (Map.Entry<UUID, List<Ownership>> entry : byProperty.entrySet()) {
			UUID propertyId = entry.getKey();
			Property property = propertyRepository.findById(propertyId).orElse(null);
			if (property == null) {
				continue;
			}
			List<Ownership> shares = entry.getValue();
			BigDecimal factor = shares.stream().map(Ownership::getSharePct)
					.reduce(BigDecimal.ZERO, BigDecimal::add)
					.divide(HUNDRED, 6, RoundingMode.HALF_UP);
			boolean wholeProperty = shares.stream().anyMatch(share -> share.getUnitId() == null);
			Set<UUID> ownedUnits = shares.stream().map(Ownership::getUnitId)
					.filter(java.util.Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
			int unitsOwned = wholeProperty ? unitRepository.findAllByPropertyIdOrderByLabelAsc(propertyId).size()
					: ownedUnits.size();

			List<Lease> occupying = leaseRepository.findAllByPropertyId(propertyId).stream()
					.filter(lease -> lease.isOccupying())
					.filter(lease -> !lease.getStartOn().isAfter(today))
					.filter(lease -> !lease.billingEnd().isBefore(today))
					.toList();
			int occupied = wholeProperty ? occupying.size()
					: (int) occupying.stream().filter(lease -> ownedUnits.contains(lease.getUnitId())).count();

			BigDecimal[] monthTotals = monthTotals(propertyId, monthStart, monthEnd, factor);
			BigDecimal receivable = invoiceRepository.findAllByPropertyIdAndStatusIn(propertyId, COLLECTIBLE)
					.stream().map(Invoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add)
					.multiply(factor).setScale(4, RoundingMode.HALF_UP);
			int pending = expenseApprovalService.pendingCount(owner.getId(), List.of(propertyId));

			properties.add(new OwnerPortalDtos.PortfolioProperty(propertyId, property.getName(),
					property.getCity(), shares.stream().map(Ownership::getSharePct)
							.reduce(BigDecimal.ZERO, BigDecimal::add),
					unitsOwned, occupied, monthTotals[0], monthTotals[1], receivable, pending));
			totalIncome = totalIncome.add(monthTotals[0]);
			totalExpenses = totalExpenses.add(monthTotals[1]);
			totalReceivable = totalReceivable.add(receivable);
			totalPending += pending;
		}

		int openStatements = statementRepository
				.findAllByOwnerIdAndStatusOrderByPeriodStartDesc(owner.getId(), StatementStatus.DRAFT).size();
		return new OwnerPortalDtos.PortfolioResponse(owner.getId(), owner.getLegalName(), today, properties,
				totalIncome, totalExpenses, totalReceivable, totalPending, openStatements);
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.StatementSummary> statements(UserPrincipal principal, String fy) {
		Owner owner = requireOwner(principal.id());
		return statementService.listForOwner(owner.getId(), fy);
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.StatementDetail statement(UserPrincipal principal, UUID statementId) {
		Owner owner = requireOwner(principal.id());
		return statementService.detailForOwner(owner.getId(), statementId);
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.LineSourceResponse lineSource(UserPrincipal principal, UUID statementId,
			UUID lineId) {
		Owner owner = requireOwner(principal.id());
		return statementService.lineSourceForOwner(owner.getId(), statementId, lineId);
	}

	@Transactional(readOnly = true)
	public byte[] statementPdf(UserPrincipal principal, UUID statementId) {
		Owner owner = requireOwner(principal.id());
		return statementService.pdfForOwner(owner.getId(), statementId);
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.PayoutResponse> payouts(UserPrincipal principal) {
		Owner owner = requireOwner(principal.id());
		return payoutService.listForOwner(owner.getId());
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.ExpenseApprovalResponse> expenseApprovals(UserPrincipal principal,
			ExpenseApprovalStatus status) {
		Owner owner = requireOwner(principal.id());
		return expenseApprovalService.listForOwner(owner.getId(), status);
	}

	@Transactional
	public OwnerPortalDtos.ExpenseApprovalResponse decideExpense(UserPrincipal principal, UUID approvalId,
			ExpenseApprovalStatus decision, String note) {
		Owner owner = requireOwner(principal.id());
		return expenseApprovalService.decideForOwner(owner.getId(), approvalId, decision, note);
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.YearEndResponse yearEnd(UserPrincipal principal, String fy) {
		Owner owner = requireOwner(principal.id());
		return statementService.yearEnd(owner.getId(), fy);
	}

	@Transactional(readOnly = true)
	public byte[] yearEndPdf(UserPrincipal principal, String fy) {
		Owner owner = requireOwner(principal.id());
		return statementService.yearEndPdf(owner.getId(), fy);
	}

	@Transactional(readOnly = true)
	public Owner requireOwner(UUID userId) {
		return ownerRepository.findByUserId(userId)
				.filter(owner -> owner.getStatus() == OwnerStatus.ACTIVE)
				.orElseThrow(() -> ApiException.notFound("OWNER_NOT_FOUND", "Owner portal access not found"));
	}

	private BigDecimal[] monthTotals(UUID propertyId, LocalDate from, LocalDate to, BigDecimal factor) {
		List<JournalEntry> entries = ledgerService.entries(from, to, propertyId);
		List<JournalLine> lines = ledgerService.linesFor(entries);
		Map<UUID, LedgerAccount> accounts = ledgerService.accountsById(lines);
		BigDecimal income = BigDecimal.ZERO;
		BigDecimal expenses = BigDecimal.ZERO;
		for (JournalLine line : lines) {
			LedgerAccount account = accounts.get(line.getAccountId());
			if (account == null) {
				continue;
			}
			if (account.getType() == AccountType.INCOME
					&& !AccountCodes.MANAGEMENT_FEE_INCOME.equals(account.getCode())) {
				income = income.add(line.getCredit().subtract(line.getDebit()));
			} else if (AccountCodes.MAINTENANCE_EXPENSE.equals(account.getCode())) {
				expenses = expenses.add(line.getDebit().subtract(line.getCredit()));
			}
		}
		return new BigDecimal[]{
				income.multiply(factor).setScale(4, RoundingMode.HALF_UP),
				expenses.multiply(factor).setScale(4, RoundingMode.HALF_UP)};
	}
}
