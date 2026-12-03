package com.propertymanagement.owner.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.domain.PaymentMethod;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.ReceiptRepository;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.repository.DocumentRepository;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.domain.AccountType;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.domain.ManagementFeeInvoice;
import com.propertymanagement.ledger.repository.JournalEntryRepository;
import com.propertymanagement.ledger.repository.ManagementFeeInvoiceRepository;
import com.propertymanagement.ledger.service.LedgerService;
import com.propertymanagement.ledger.web.dto.ManagementFeeDtos;
import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.repository.WorkOrderRepository;
import com.propertymanagement.owner.domain.OwnerPayout;
import com.propertymanagement.owner.domain.OwnerStatement;
import com.propertymanagement.owner.domain.StatementLine;
import com.propertymanagement.owner.domain.StatementLineType;
import com.propertymanagement.owner.domain.StatementStatus;
import com.propertymanagement.owner.repository.OwnerPayoutRepository;
import com.propertymanagement.owner.repository.OwnerStatementRepository;
import com.propertymanagement.owner.repository.StatementLineRepository;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.domain.Ownership;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.OwnershipRepository;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Generates, publishes and reads owner statements. A statement is computed from the ledger and
 * billing records for one continuous ownership segment, so a mid-month ownership change produces
 * two statements with clipped period dates. Published statements are immutable.
 */
@Service
public class OwnerStatementService {

	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private final OwnerStatementRepository statementRepository;
	private final StatementLineRepository lineRepository;
	private final OwnerPayoutRepository payoutRepository;
	private final OwnerRepository ownerRepository;
	private final PropertyRepository propertyRepository;
	private final OwnershipRepository ownershipRepository;
	private final ManagementFeeInvoiceRepository managementFeeRepository;
	private final ReceiptRepository receiptRepository;
	private final JournalEntryRepository journalEntryRepository;
	private final WorkOrderRepository workOrderRepository;
	private final DocumentRepository documentRepository;
	private final LedgerService ledgerService;
	private final OwnerStatementPdfService pdfService;
	private final AccessService accessService;
	private final AuditService auditService;

	public OwnerStatementService(OwnerStatementRepository statementRepository,
			StatementLineRepository lineRepository, OwnerPayoutRepository payoutRepository,
			OwnerRepository ownerRepository, PropertyRepository propertyRepository,
			OwnershipRepository ownershipRepository, ManagementFeeInvoiceRepository managementFeeRepository,
			ReceiptRepository receiptRepository, JournalEntryRepository journalEntryRepository,
			WorkOrderRepository workOrderRepository, DocumentRepository documentRepository,
			LedgerService ledgerService, OwnerStatementPdfService pdfService, AccessService accessService,
			AuditService auditService) {
		this.statementRepository = statementRepository;
		this.lineRepository = lineRepository;
		this.payoutRepository = payoutRepository;
		this.ownerRepository = ownerRepository;
		this.propertyRepository = propertyRepository;
		this.ownershipRepository = ownershipRepository;
		this.managementFeeRepository = managementFeeRepository;
		this.receiptRepository = receiptRepository;
		this.journalEntryRepository = journalEntryRepository;
		this.workOrderRepository = workOrderRepository;
		this.documentRepository = documentRepository;
		this.ledgerService = ledgerService;
		this.pdfService = pdfService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	// ---- Staff operations ----------------------------------------------

	@Transactional
	public List<OwnerPortalDtos.StatementSummary> generate(UUID propertyId, UUID ownerId, String period,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Property property = property(propertyId);
		Owner owner = owner(ownerId);
		YearMonth month = OwnerPeriods.month(period);
		LocalDate monthStart = month.atDay(1);
		LocalDate monthEnd = month.atEndOfMonth();

		List<Ownership> shares = ownershipRepository.findAllByOwnerIdOrderByEffectiveFromAsc(ownerId).stream()
				.filter(share -> share.getPropertyId().equals(propertyId))
				.filter(share -> share.overlaps(monthStart, monthEnd))
				.toList();
		if (shares.isEmpty()) {
			throw ApiException.badRequest("OWNERSHIP_NOT_FOUND",
					"The owner has no ownership share in this property for the period");
		}

		List<OwnerPortalDtos.StatementSummary> result = new ArrayList<>();
		for (OwnershipSegment segment : segments(shares, monthStart, monthEnd)) {
			OwnerStatement statement = statementRepository
					.findByOwnerIdAndPropertyIdAndPeriodStartAndPeriodEnd(ownerId, propertyId,
							segment.start(), segment.end())
					.orElseGet(() -> buildStatement(owner, property, segment.sharePct(),
							segment.start(), segment.end()));
			result.add(summary(statement, property.getName()));
		}
		return result;
	}

	/**
	 * Splits a month into ranges where the owner's total share is constant. Multiple unit shares
	 * held for the same dates are combined, so one statement covers the whole holding.
	 */
	private List<OwnershipSegment> segments(List<Ownership> shares, LocalDate monthStart,
			LocalDate monthEnd) {
		java.util.TreeSet<LocalDate> boundaries = new java.util.TreeSet<>();
		boundaries.add(monthStart);
		boundaries.add(monthEnd.plusDays(1));
		for (Ownership share : shares) {
			if (share.getEffectiveFrom().isAfter(monthStart)
					&& !share.getEffectiveFrom().isAfter(monthEnd)) {
				boundaries.add(share.getEffectiveFrom());
			}
			if (share.getEffectiveTo() != null) {
				LocalDate after = share.getEffectiveTo().plusDays(1);
				if (after.isAfter(monthStart) && !after.isAfter(monthEnd.plusDays(1))) {
					boundaries.add(after);
				}
			}
		}

		List<LocalDate> dates = new ArrayList<>(boundaries);
		List<OwnershipSegment> segments = new ArrayList<>();
		for (int i = 0; i < dates.size() - 1; i++) {
			LocalDate start = dates.get(i);
			LocalDate end = dates.get(i + 1).minusDays(1);
			if (start.isAfter(end)) {
				continue;
			}
			BigDecimal sharePct = shares.stream()
					.filter(share -> share.isActiveOn(start))
					.map(Ownership::getSharePct)
					.reduce(BigDecimal.ZERO, BigDecimal::add);
			if (sharePct.signum() <= 0) {
				continue;
			}
			OwnershipSegment last = segments.isEmpty() ? null : segments.get(segments.size() - 1);
			if (last != null && last.sharePct().compareTo(sharePct) == 0
					&& last.end().plusDays(1).equals(start)) {
				segments.remove(segments.size() - 1);
				segments.add(new OwnershipSegment(last.start(), end, sharePct));
			} else {
				segments.add(new OwnershipSegment(start, end, sharePct));
			}
		}
		return segments;
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.StatementSummary> list(UUID propertyId, UUID ownerId, String fy,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Property property = property(propertyId);
		List<OwnerStatement> statements = fy == null || fy.isBlank()
				? statementRepository.findAllByOwnerIdAndPropertyIdOrderByPeriodStartDesc(ownerId, propertyId)
				: statementRepository.findAllByOwnerIdAndPropertyIdOrderByPeriodStartDesc(ownerId, propertyId)
						.stream().filter(statement -> statement.getFyLabel().equals(fy.trim())).toList();
		return statements.stream().map(statement -> summary(statement, property.getName())).toList();
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.StatementDetail detail(UUID propertyId, UUID statementId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		OwnerStatement statement = statementRepository.findByIdAndPropertyId(statementId, propertyId)
				.orElseThrow(() -> ApiException.notFound("STATEMENT_NOT_FOUND", "Statement not found"));
		return detail(statement);
	}

	@Transactional
	public OwnerPortalDtos.StatementDetail publish(UUID propertyId, UUID statementId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		OwnerStatement statement = statementRepository.findByIdAndPropertyId(statementId, propertyId)
				.orElseThrow(() -> ApiException.notFound("STATEMENT_NOT_FOUND", "Statement not found"));
		publishInternal(statement, principal.id());
		return detail(statement);
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.LineSourceResponse lineSource(UUID propertyId, UUID statementId, UUID lineId,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		OwnerStatement statement = statementRepository.findByIdAndPropertyId(statementId, propertyId)
				.orElseThrow(() -> ApiException.notFound("STATEMENT_NOT_FOUND", "Statement not found"));
		return lineSource(statement, lineId);
	}

	@Transactional(readOnly = true)
	public byte[] pdf(UUID propertyId, UUID statementId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		OwnerStatement statement = statementRepository.findByIdAndPropertyId(statementId, propertyId)
				.orElseThrow(() -> ApiException.notFound("STATEMENT_NOT_FOUND", "Statement not found"));
		return pdfService.render(statement, detail(statement).lines());
	}

	// ---- Owner portal --------------------------------------------------

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.StatementSummary> listForOwner(UUID ownerId, String fy) {
		List<OwnerStatement> statements = (fy == null || fy.isBlank()
				? statementRepository.findAllByOwnerIdOrderByPeriodStartDesc(ownerId)
				: statementRepository.findAllByOwnerIdAndFyLabelOrderByPeriodStartAsc(ownerId, fy.trim()))
				.stream().filter(statement -> statement.getStatus() == StatementStatus.PUBLISHED).toList();
		Map<UUID, String> properties = propertyNames(statements);
		return statements.stream()
				.map(statement -> summary(statement, properties.get(statement.getPropertyId())))
				.toList();
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.StatementDetail detailForOwner(UUID ownerId, UUID statementId) {
		return detail(publishedForOwner(ownerId, statementId));
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.LineSourceResponse lineSourceForOwner(UUID ownerId, UUID statementId, UUID lineId) {
		return lineSource(publishedForOwner(ownerId, statementId), lineId);
	}

	@Transactional(readOnly = true)
	public byte[] pdfForOwner(UUID ownerId, UUID statementId) {
		OwnerStatement statement = publishedForOwner(ownerId, statementId);
		return pdfService.render(statement, detail(statement).lines());
	}

	@Transactional(readOnly = true)
	public OwnerPortalDtos.YearEndResponse yearEnd(UUID ownerId, String fy) {
		Owner owner = owner(ownerId);
		OwnerPeriods.FyRange range = OwnerPeriods.fyRange(fy);
		List<OwnerStatement> statements = statementRepository
				.findAllByOwnerIdAndFyLabelOrderByPeriodStartAsc(ownerId, range.label()).stream()
				.filter(statement -> statement.getStatus() == StatementStatus.PUBLISHED).toList();
		Map<UUID, String> properties = propertyNames(statements);

		Map<UUID, List<OwnerStatement>> byProperty = statements.stream()
				.collect(Collectors.groupingBy(OwnerStatement::getPropertyId, LinkedHashMap::new,
						Collectors.toList()));
		List<OwnerPortalDtos.PropertyYearEnd> propertyTotals = new ArrayList<>();
		for (Map.Entry<UUID, List<OwnerStatement>> entry : byProperty.entrySet()) {
			List<OwnerStatement> rows = entry.getValue();
			propertyTotals.add(new OwnerPortalDtos.PropertyYearEnd(entry.getKey(),
					properties.get(entry.getKey()),
					sum(rows, OwnerStatement::getGrossIncome),
					sum(rows, OwnerStatement::getExpenses),
					sum(rows, OwnerStatement::getManagementFee),
					sum(rows, OwnerStatement::getGstOnFee),
					sum(rows, OwnerStatement::getTdsCredit),
					sum(rows, OwnerStatement::getNetToOwner)));
		}

		List<UUID> statementIds = statements.stream().map(OwnerStatement::getId).toList();
		List<StatementLine> lines = statementIds.isEmpty() ? List.of()
				: lineRepository.findAllByStatementIdInOrderByLineDateAscCreatedAtAsc(statementIds);
		Map<String, BigDecimal> incomeByCategory = new LinkedHashMap<>();
		Map<String, BigDecimal> expenseByCategory = new LinkedHashMap<>();
		BigDecimal tdsCredit = BigDecimal.ZERO;
		for (StatementLine line : lines) {
			if (line.getLineType() == StatementLineType.INCOME) {
				incomeByCategory.merge(category(line), line.getAmount(), BigDecimal::add);
			} else if (line.getLineType() == StatementLineType.EXPENSE) {
				expenseByCategory.merge(category(line), line.getAmount(), BigDecimal::add);
			} else if (line.getLineType() == StatementLineType.TDS) {
				tdsCredit = tdsCredit.add(line.getAmount());
			}
		}

		List<OwnerPortalDtos.CategoryAmount> income = incomeByCategory.entrySet().stream()
				.map(entry -> new OwnerPortalDtos.CategoryAmount(entry.getKey(),
						OwnerPeriods.money(entry.getValue())))
				.toList();
		List<OwnerPortalDtos.CategoryAmount> expenses = expenseByCategory.entrySet().stream()
				.map(entry -> new OwnerPortalDtos.CategoryAmount(entry.getKey(),
						OwnerPeriods.money(entry.getValue())))
				.toList();

		List<OwnerPayout> payouts = payoutRepository.findAllByOwnerIdAndPaidOnBetweenOrderByPaidOnAsc(
				ownerId, range.from(), range.to());

		List<OwnerPortalDtos.DocumentSummary> documents = new ArrayList<>();
		for (UUID propertyId : byProperty.keySet()) {
			for (Document document : documentRepository.findAllByOwnerTypeAndOwnerIdOrderByCreatedAtDesc(
					Document.OWNER_PROPERTY, propertyId)) {
				documents.add(new OwnerPortalDtos.DocumentSummary(document.getId(),
						document.getClassification().name(), document.getFileName(), document.getCreatedAt()));
			}
		}

		List<OwnerPortalDtos.StatementSummary> summaries = statements.stream()
				.sorted(Comparator.comparing(OwnerStatement::getPeriodStart))
				.map(statement -> summary(statement, properties.get(statement.getPropertyId())))
				.toList();

		return new OwnerPortalDtos.YearEndResponse(range.label(), range.from(), range.to(), ownerId,
				owner.getLegalName(), propertyTotals, summaries, income, expenses,
				OwnerPeriods.money(tdsCredit),
				payouts.stream().map(OwnerPortalDtos.PayoutResponse::from).toList(), documents);
	}

	@Transactional(readOnly = true)
	public byte[] yearEndPdf(UUID ownerId, String fy) {
		return pdfService.renderYearEnd(yearEnd(ownerId, fy));
	}

	// ---- Internals -----------------------------------------------------

	private OwnerStatement buildStatement(Owner owner, Property property, BigDecimal sharePct,
			LocalDate periodStart, LocalDate periodEnd) {
		BigDecimal factor = sharePct.divide(HUNDRED, 6, RoundingMode.HALF_UP);

		OwnerStatement statement = new OwnerStatement();
		statement.setOwnerId(owner.getId());
		statement.setPropertyId(property.getId());
		statement.setPeriodStart(periodStart);
		statement.setPeriodEnd(periodEnd);
		statement.setFyLabel(OwnerPeriods.fyLabel(periodStart));
		statement.setStatus(StatementStatus.DRAFT);
		statementRepository.save(statement);

		List<StatementLine> lines = new ArrayList<>();
		BigDecimal gross = BigDecimal.ZERO;
		BigDecimal expenses = BigDecimal.ZERO;
		BigDecimal fee = BigDecimal.ZERO;
		BigDecimal gst = BigDecimal.ZERO;
		BigDecimal tds = BigDecimal.ZERO;

		List<JournalEntry> entries = ledgerService.entries(periodStart, periodEnd, property.getId());
		List<JournalLine> journalLines = ledgerService.linesFor(entries);
		Map<UUID, JournalEntry> entryById = entries.stream()
				.collect(Collectors.toMap(JournalEntry::getId, Function.identity()));
		Map<UUID, LedgerAccount> accounts = ledgerService.accountsById(journalLines);
		for (JournalLine journalLine : journalLines) {
			LedgerAccount account = accounts.get(journalLine.getAccountId());
			JournalEntry entry = entryById.get(journalLine.getEntryId());
			if (account == null || entry == null) {
				continue;
			}
			if (account.getType() == AccountType.INCOME
					&& !AccountCodes.MANAGEMENT_FEE_INCOME.equals(account.getCode())) {
				BigDecimal amount = OwnerPeriods.money(
						journalLine.getCredit().subtract(journalLine.getDebit()).multiply(factor));
				if (amount.signum() > 0) {
					lines.add(line(statement.getId(), StatementLineType.INCOME, account.getName(),
							description(journalLine, entry), amount, entry.getSourceType(),
							entry.getSourceId(), entry.getId(), entry.getEntryDate()));
					gross = gross.add(amount);
				}
			} else if (AccountCodes.MAINTENANCE_EXPENSE.equals(account.getCode())) {
				BigDecimal amount = OwnerPeriods.money(
						journalLine.getDebit().subtract(journalLine.getCredit()).multiply(factor));
				if (amount.signum() > 0) {
					lines.add(line(statement.getId(), StatementLineType.EXPENSE, account.getName(),
							description(journalLine, entry), amount, entry.getSourceType(),
							entry.getSourceId(), entry.getId(), entry.getEntryDate()));
					expenses = expenses.add(amount);
				}
			}
		}

		for (ManagementFeeInvoice invoice : managementFeeRepository
				.findAllByPropertyIdAndIssuedOnBetweenOrderByIssuedOnAsc(property.getId(),
						periodStart, periodEnd)) {
			if (invoice.getOwnerId() != null && !invoice.getOwnerId().equals(owner.getId())) {
				continue;
			}
			BigDecimal invoiceFactor = invoice.getOwnerId() == null ? factor : BigDecimal.ONE;
			BigDecimal baseFee = OwnerPeriods.money(invoice.getBaseFee().multiply(invoiceFactor));
			BigDecimal gstAmount = OwnerPeriods.money(invoice.getGstAmount().multiply(invoiceFactor));
			if (baseFee.signum() > 0) {
				lines.add(line(statement.getId(), StatementLineType.MANAGEMENT_FEE,
						"Management fee", "Management fee " + invoice.getInvoiceNo(), baseFee,
						"MANAGEMENT_FEE", invoice.getId(), invoice.getJournalEntryId(), invoice.getIssuedOn()));
				fee = fee.add(baseFee);
			}
			if (gstAmount.signum() > 0) {
				lines.add(line(statement.getId(), StatementLineType.GST, "GST on management fee",
						"GST " + invoice.getGstRate().stripTrailingZeros().toPlainString() + "% on "
								+ invoice.getInvoiceNo(),
						gstAmount, "MANAGEMENT_FEE", invoice.getId(), invoice.getJournalEntryId(),
						invoice.getIssuedOn()));
				gst = gst.add(gstAmount);
			}
		}

		for (Receipt receipt : receiptRepository.findAllByPropertyIdAndMethodAndStatusAndReceivedOnBetween(
				property.getId(), PaymentMethod.TDS_CERTIFICATE, ReceiptStatus.CLEARED, periodStart, periodEnd)) {
			BigDecimal amount = OwnerPeriods.money(receipt.getAmount().multiply(factor));
			if (amount.signum() > 0) {
				lines.add(line(statement.getId(), StatementLineType.TDS, "TDS credit",
						"TDS certificate " + receipt.getReceiptNo(), amount, "RECEIPT", receipt.getId(),
						null, receipt.getReceivedOn()));
				tds = tds.add(amount);
			}
		}

		statement.setGrossIncome(OwnerPeriods.money(gross));
		statement.setExpenses(OwnerPeriods.money(expenses));
		statement.setManagementFee(OwnerPeriods.money(fee));
		statement.setGstOnFee(OwnerPeriods.money(gst));
		statement.setTdsCredit(OwnerPeriods.money(tds));
		statement.setNetToOwner(OwnerPeriods.money(gross.subtract(expenses).subtract(fee).subtract(gst)));
		statementRepository.save(statement);
		lineRepository.saveAll(lines);

		auditService.record("owner_statement.generated", "OwnerStatement", statement.getId(), null,
				Map.of("ownerId", owner.getId().toString(), "propertyId", property.getId().toString(),
						"periodStart", periodStart, "periodEnd", periodEnd,
						"netToOwner", statement.getNetToOwner()));
		return statement;
	}

	private void publishInternal(OwnerStatement statement, UUID actorId) {
		if (statement.getStatus() == StatementStatus.PUBLISHED) {
			return;
		}
		LocalDate entryDate = statement.getPeriodEnd().isAfter(LocalDate.now())
				? LocalDate.now() : statement.getPeriodEnd();

		BigDecimal distribution = OwnerPeriods.money(
				statement.getGrossIncome().subtract(statement.getExpenses()));
		if (distribution.signum() != 0) {
			List<LedgerService.PostingLine> postings = distribution.signum() > 0
					? List.of(
							LedgerService.PostingLine.debit(AccountCodes.OWNER_DISTRIBUTIONS,
									distribution, "Owner distribution " + statement.getId(),
									statement.getPropertyId(), null),
							LedgerService.PostingLine.credit(AccountCodes.OWNER_PAYABLE,
									distribution, "Owner distribution " + statement.getId(),
									statement.getPropertyId(), null))
					: List.of(
							LedgerService.PostingLine.debit(AccountCodes.OWNER_PAYABLE,
									distribution.negate(), "Owner distribution " + statement.getId(),
									statement.getPropertyId(), null),
							LedgerService.PostingLine.credit(AccountCodes.OWNER_DISTRIBUTIONS,
									distribution.negate(), "Owner distribution " + statement.getId(),
									statement.getPropertyId(), null));
			ledgerService.post("OWNER_STATEMENT:" + statement.getId() + ":DISTRIBUTION", "OWNER_STATEMENT",
					statement.getId(), entryDate, "Owner statement distribution", statement.getPropertyId(),
					actorId, postings);
		}

		BigDecimal feeSettlement = OwnerPeriods.money(
				statement.getManagementFee().add(statement.getGstOnFee()));
		if (feeSettlement.signum() > 0) {
			ledgerService.post("OWNER_STATEMENT:" + statement.getId() + ":FEE_SETTLEMENT", "OWNER_STATEMENT",
					statement.getId(), entryDate, "Management fee settlement",
					statement.getPropertyId(), actorId,
					List.of(LedgerService.PostingLine.debit(AccountCodes.OWNER_PAYABLE, feeSettlement,
									"Management fee settled from owner funds", statement.getPropertyId(), null),
							LedgerService.PostingLine.credit(AccountCodes.OWNER_RECEIVABLE, feeSettlement,
									"Management fee settled from owner funds", statement.getPropertyId(), null)));
		}

		statement.setStatus(StatementStatus.PUBLISHED);
		statement.setPublishedAt(java.time.Instant.now());
		statementRepository.save(statement);
		auditService.record("owner_statement.published", "OwnerStatement", statement.getId(), null,
				Map.of("netToOwner", statement.getNetToOwner(), "periodStart", statement.getPeriodStart(),
						"periodEnd", statement.getPeriodEnd()));
	}

	private OwnerPortalDtos.StatementDetail detail(OwnerStatement statement) {
		String propertyName = propertyRepository.findById(statement.getPropertyId())
				.map(Property::getName).orElse(null);
		List<OwnerPortalDtos.StatementLineResponse> lines = lineRepository
				.findAllByStatementIdOrderByLineDateAscCreatedAtAsc(statement.getId()).stream()
				.map(OwnerPortalDtos.StatementLineResponse::from)
				.toList();
		return new OwnerPortalDtos.StatementDetail(summary(statement, propertyName), lines);
	}

	private OwnerPortalDtos.LineSourceResponse lineSource(OwnerStatement statement, UUID lineId) {
		StatementLine line = lineRepository.findByIdAndStatementId(lineId, statement.getId())
				.orElseThrow(() -> ApiException.notFound("STATEMENT_LINE_NOT_FOUND", "Statement line not found"));
		com.propertymanagement.ledger.web.dto.LedgerDtos.JournalEntryResponse journalEntry = null;
		ManagementFeeDtos.Response managementFee = null;
		OwnerPortalDtos.ReceiptSource receiptSource = null;
		OwnerPortalDtos.WorkOrderSource workOrderSource = null;

		if (line.getEntryId() != null) {
			JournalEntry entry = journalEntryRepository.findById(line.getEntryId()).orElse(null);
			if (entry != null) {
				journalEntry = ledgerService.journalEntry(entry);
			}
		}
		if ("MANAGEMENT_FEE".equals(line.getSourceType()) && line.getSourceId() != null) {
			managementFee = managementFeeRepository.findById(line.getSourceId())
					.map(invoice -> ManagementFeeDtos.Response.from(invoice, null))
					.orElse(null);
		} else if ("RECEIPT".equals(line.getSourceType()) && line.getSourceId() != null) {
			receiptSource = receiptRepository.findById(line.getSourceId())
					.map(receipt -> new OwnerPortalDtos.ReceiptSource(receipt.getId(),
							receipt.getReceiptNo(), receipt.getMethod().name(), receipt.getAmount(),
							receipt.getReceivedOn(), receipt.getReference(), receipt.getStatus().name()))
					.orElse(null);
		} else if ("WORK_ORDER".equals(line.getSourceType()) && line.getSourceId() != null) {
			workOrderSource = workOrderRepository.findById(line.getSourceId())
					.map(workOrder -> new OwnerPortalDtos.WorkOrderSource(workOrder.getId(),
							workOrder.getWorkOrderNo(), workOrder.getTitle(),
							workOrder.getStatus().name(), workOrder.getLabourCost(),
							workOrder.getMaterialsCost(), workOrder.getVendorName()))
					.orElse(null);
		}
		return new OwnerPortalDtos.LineSourceResponse(
				OwnerPortalDtos.StatementLineResponse.from(line), journalEntry, managementFee,
				receiptSource, workOrderSource);
	}

	private OwnerPortalDtos.StatementSummary summary(OwnerStatement statement, String propertyName) {
		return OwnerPortalDtos.StatementSummary.from(statement, propertyName);
	}

	private Property property(UUID propertyId) {
		return propertyRepository.findById(propertyId)
				.orElseThrow(() -> ApiException.notFound("PROPERTY_NOT_FOUND", "Property not found"));
	}

	private Owner owner(UUID ownerId) {
		return ownerRepository.findById(ownerId)
				.orElseThrow(() -> ApiException.notFound("OWNER_NOT_FOUND", "Owner not found"));
	}

	private OwnerStatement publishedForOwner(UUID ownerId, UUID statementId) {
		return statementRepository.findByIdAndOwnerId(statementId, ownerId)
				.filter(statement -> statement.getStatus() == StatementStatus.PUBLISHED)
				.orElseThrow(() -> ApiException.notFound("STATEMENT_NOT_FOUND", "Statement not found"));
	}

	private Map<UUID, String> propertyNames(List<OwnerStatement> statements) {
		Map<UUID, String> names = new HashMap<>();
		for (UUID propertyId : statements.stream().map(OwnerStatement::getPropertyId).distinct().toList()) {
			propertyRepository.findById(propertyId)
					.ifPresent(property -> names.put(propertyId, property.getName()));
		}
		return names;
	}

	private static StatementLine line(UUID statementId, StatementLineType type, String category,
			String description, BigDecimal amount, String sourceType, UUID sourceId, UUID entryId,
			LocalDate lineDate) {
		StatementLine line = new StatementLine();
		line.setStatementId(statementId);
		line.setLineType(type);
		line.setCategory(category);
		line.setDescription(description);
		line.setAmount(amount);
		line.setSourceType(sourceType);
		line.setSourceId(sourceId);
		line.setEntryId(entryId);
		line.setLineDate(lineDate);
		return line;
	}

	private static String description(JournalLine line, JournalEntry entry) {
		return line.getDescription() == null ? entry.getMemo() : line.getDescription();
	}

	private static String category(StatementLine line) {
		return line.getCategory() == null ? line.getLineType().name() : line.getCategory();
	}

	private static BigDecimal sum(List<OwnerStatement> statements,
			Function<OwnerStatement, BigDecimal> getter) {
		return OwnerPeriods.money(statements.stream().map(getter)
				.reduce(BigDecimal.ZERO, BigDecimal::add));
	}

	private record OwnershipSegment(LocalDate start, LocalDate end, BigDecimal sharePct) {
	}
}
