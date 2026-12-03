package com.propertymanagement.ledger.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.service.NumberSequenceService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.domain.AccountType;
import com.propertymanagement.ledger.domain.AccountingPeriod;
import com.propertymanagement.ledger.domain.AccountingPeriodStatus;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.JournalStatus;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.domain.LedgerPosting;
import com.propertymanagement.ledger.repository.AccountingPeriodRepository;
import com.propertymanagement.ledger.repository.JournalEntryRepository;
import com.propertymanagement.ledger.repository.JournalLineRepository;
import com.propertymanagement.ledger.repository.LedgerAccountRepository;
import com.propertymanagement.ledger.repository.LedgerPostingRepository;
import com.propertymanagement.ledger.web.dto.LedgerDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The double-entry ledger. Every posting is balanced before it is written and every
 * event-driven posting carries an idempotency key, so replaying an event cannot double-post.
 */
@Service
public class LedgerService {

	public record PostingLine(String accountCode, BigDecimal debit, BigDecimal credit, String description,
			UUID propertyId, UUID leaseId) {

		public static PostingLine debit(String accountCode, BigDecimal amount, String description, UUID propertyId,
				UUID leaseId) {
			return new PostingLine(accountCode, amount, BigDecimal.ZERO, description, propertyId, leaseId);
		}

		public static PostingLine credit(String accountCode, BigDecimal amount, String description, UUID propertyId,
				UUID leaseId) {
			return new PostingLine(accountCode, BigDecimal.ZERO, amount, description, propertyId, leaseId);
		}
	}

	private static final LocalDate EARLIEST = LocalDate.of(1970, 1, 1);

	private final LedgerAccountRepository accountRepository;
	private final JournalEntryRepository entryRepository;
	private final JournalLineRepository lineRepository;
	private final LedgerPostingRepository postingRepository;
	private final AccountingPeriodRepository periodRepository;
	private final NumberSequenceService numberSequenceService;
	private final AuditService auditService;

	public LedgerService(LedgerAccountRepository accountRepository, JournalEntryRepository entryRepository,
			JournalLineRepository lineRepository, LedgerPostingRepository postingRepository,
			AccountingPeriodRepository periodRepository, NumberSequenceService numberSequenceService,
			AuditService auditService) {
		this.accountRepository = accountRepository;
		this.entryRepository = entryRepository;
		this.lineRepository = lineRepository;
		this.postingRepository = postingRepository;
		this.periodRepository = periodRepository;
		this.numberSequenceService = numberSequenceService;
		this.auditService = auditService;
	}

	// ---- Posting -------------------------------------------------------

	/**
	 * Posts a balanced entry once per {@code postingKey}. Re-delivery returns the original entry.
	 */
	@Transactional
	public JournalEntry post(String postingKey, String sourceType, UUID sourceId, LocalDate entryDate,
			String memo, UUID propertyId, UUID postedBy, List<PostingLine> lines) {
		Optional<LedgerPosting> existing = postingRepository.findByPostingKey(postingKey);
		if (existing.isPresent()) {
			UUID entryId = existing.get().getEntryId();
			return entryId == null ? null : entryRepository.findById(entryId).orElse(null);
		}
		guardPeriod(entryDate);

		for (PostingLine line : lines) {
			if (amount(line.debit()).signum() < 0 || amount(line.credit()).signum() < 0) {
				throw ApiException.badRequest("INVALID_JOURNAL_AMOUNT", "Journal amounts cannot be negative");
			}
			if (amount(line.debit()).signum() > 0 && amount(line.credit()).signum() > 0) {
				throw ApiException.badRequest("INVALID_JOURNAL_LINE",
						"A journal line is either a debit or a credit, not both");
			}
		}

		List<PostingLine> normalized = lines.stream()
				.filter(line -> amount(line.debit()).signum() > 0 || amount(line.credit()).signum() > 0)
				.toList();
		if (normalized.isEmpty()) {
			return null;
		}
		BigDecimal debitTotal = normalized.stream().map(line -> amount(line.debit()))
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal creditTotal = normalized.stream().map(line -> amount(line.credit()))
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		if (debitTotal.compareTo(creditTotal) != 0) {
			throw ApiException.conflict("JOURNAL_NOT_BALANCED",
					"Journal entry is not balanced: debits " + debitTotal + ", credits " + creditTotal);
		}

		JournalEntry entry = new JournalEntry();
		entry.setEntryNo(numberSequenceService.next("JE", entryDate));
		entry.setEntryDate(entryDate);
		entry.setMemo(memo);
		entry.setSourceType(sourceType);
		entry.setSourceId(sourceId);
		entry.setPropertyId(propertyId);
		entry.setStatus(JournalStatus.POSTED);
		entry.setPostedBy(postedBy);
		entryRepository.save(entry);

		for (PostingLine line : normalized) {
			LedgerAccount account = requireAccount(line.accountCode());
			JournalLine journalLine = new JournalLine();
			journalLine.setEntryId(entry.getId());
			journalLine.setAccountId(account.getId());
			journalLine.setDebit(amount(line.debit()));
			journalLine.setCredit(amount(line.credit()));
			journalLine.setDescription(line.description());
			journalLine.setPropertyId(line.propertyId() == null ? propertyId : line.propertyId());
			journalLine.setLeaseId(line.leaseId());
			lineRepository.save(journalLine);
		}

		postingRepository.save(new LedgerPosting(postingKey, entry.getId()));
		return entry;
	}

	@Transactional
	public LedgerDtos.JournalEntryResponse postManual(LedgerDtos.ManualJournalRequest request,
			UserPrincipal principal) {
		if (request.entryDate().isAfter(LocalDate.now().plusDays(1))) {
			throw ApiException.badRequest("FUTURE_JOURNAL_DATE", "Journal entries cannot be dated in the future");
		}
		for (LedgerDtos.PostingLineRequest line : request.lines()) {
			if (line.accountCode() == null || !accountRepository.existsByCode(line.accountCode().trim())) {
				throw ApiException.badRequest("ACCOUNT_NOT_FOUND",
						"Account " + line.accountCode() + " does not exist");
			}
		}
		List<PostingLine> lines = request.lines().stream()
				.map(line -> new PostingLine(line.accountCode().trim(), line.debit(), line.credit(),
						line.description(), null, line.leaseId()))
				.toList();
		JournalEntry entry = post("MANUAL:" + UUID.randomUUID(), "MANUAL", null, request.entryDate(),
				request.memo(), null, principal.id(), lines);
		if (entry == null) {
			throw ApiException.badRequest("EMPTY_JOURNAL", "A journal entry needs at least one amount");
		}
		auditService.record("ledger.manual_entry", "JournalEntry", entry.getId(), null,
				Map.of("entryNo", entry.getEntryNo(), "lines", lines.size()));
		return journalEntry(entry);
	}

	// ---- Chart of accounts --------------------------------------------

	@Transactional(readOnly = true)
	public List<LedgerDtos.AccountResponse> accounts(UserPrincipal principal) {
		requireLedgerRead(principal);
		return accountRepository.findAllByOrderByCodeAsc().stream()
				.map(LedgerDtos.AccountResponse::from)
				.toList();
	}

	@Transactional
	public LedgerDtos.AccountResponse createAccount(LedgerDtos.CreateAccountRequest request,
			UserPrincipal principal) {
		requireLedgerWrite(principal);
		String code = request.code().trim();
		if (accountRepository.existsByCode(code)) {
			throw ApiException.conflict("ACCOUNT_CODE_EXISTS", "An account with code " + code + " already exists");
		}
		LedgerAccount account = new LedgerAccount();
		account.setCode(code);
		account.setName(request.name().trim());
		account.setType(request.type());
		account.setSystemAccount(false);
		account.setActive(true);
		accountRepository.save(account);
		auditService.record("ledger.account_created", "LedgerAccount", account.getId(), null,
				Map.of("code", code, "name", account.getName(), "type", account.getType().name()));
		return LedgerDtos.AccountResponse.from(account);
	}

	@Transactional(readOnly = true)
	public LedgerAccount requireAccount(String code) {
		return accountRepository.findByCode(code)
				.orElseThrow(() -> new IllegalStateException("Chart of accounts is missing " + code));
	}

	// ---- Journals ------------------------------------------------------

	@Transactional(readOnly = true)
	public Page<LedgerDtos.JournalEntryResponse> journal(UUID propertyId, LocalDate from, LocalDate to,
			Pageable pageable, UserPrincipal principal) {
		requireLedgerRead(principal);
		LocalDate start = from == null ? EARLIEST : from;
		LocalDate end = to == null ? LocalDate.now() : to;
		if (start.isAfter(end)) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "The start date must be on or before the end date");
		}
		Page<JournalEntry> entries = propertyId == null
				? entryRepository.findAllByEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(start, end, pageable)
				: entryRepository.findAllByPropertyIdAndEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(
						propertyId, start, end, pageable);
		return entries.map(this::journalEntry);
	}

	@Transactional(readOnly = true)
	public LedgerDtos.JournalEntryResponse journalEntry(UUID entryId, UserPrincipal principal) {
		requireLedgerRead(principal);
		JournalEntry entry = entryRepository.findById(entryId)
				.orElseThrow(() -> ApiException.notFound("JOURNAL_NOT_FOUND", "Journal entry not found"));
		return journalEntry(entry);
	}

	public LedgerDtos.JournalEntryResponse journalEntry(JournalEntry entry) {
		List<JournalLine> lines = lineRepository.findAllByEntryIdOrderByCreatedAtAsc(entry.getId());
		Map<UUID, LedgerAccount> accounts = accountsById(lines);
		List<LedgerDtos.JournalLineResponse> responses = lines.stream()
				.map(line -> LedgerDtos.JournalLineResponse.from(line, accounts.get(line.getAccountId())))
				.toList();
		return LedgerDtos.JournalEntryResponse.from(entry, responses);
	}

	// ---- Reports -------------------------------------------------------

	@Transactional(readOnly = true)
	public LedgerDtos.TrialBalanceResponse trialBalance(LocalDate from, LocalDate to, UUID propertyId,
			UserPrincipal principal) {
		requireLedgerRead(principal);
		LocalDate start = from == null ? EARLIEST : from;
		LocalDate end = to == null ? LocalDate.now() : to;
		if (start.isAfter(end)) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "The start date must be on or before the end date");
		}
		List<JournalEntry> entries = propertyId == null
				? entryRepository.findAllByEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(start, end)
				: entryRepository.findAllByPropertyIdAndEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(
						propertyId, start, end);
		Map<UUID, BigDecimal[]> totals = new HashMap<>();
		if (!entries.isEmpty()) {
			List<UUID> ids = entries.stream().map(JournalEntry::getId).toList();
			for (JournalLine line : lineRepository.findAllByEntryIdInOrderByCreatedAtAsc(ids)) {
				BigDecimal[] pair = totals.computeIfAbsent(line.getAccountId(),
						key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
				pair[0] = pair[0].add(line.getDebit());
				pair[1] = pair[1].add(line.getCredit());
			}
		}
		List<LedgerDtos.TrialBalanceRow> rows = new ArrayList<>();
		BigDecimal totalDebit = BigDecimal.ZERO;
		BigDecimal totalCredit = BigDecimal.ZERO;
		for (LedgerAccount account : accountRepository.findAllByOrderByCodeAsc()) {
			BigDecimal[] pair = totals.getOrDefault(account.getId(),
					new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
			if (pair[0].signum() == 0 && pair[1].signum() == 0 && !account.isActive()) {
				continue;
			}
			BigDecimal balance = signed(account.getType(), pair[0], pair[1]);
			rows.add(new LedgerDtos.TrialBalanceRow(account.getCode(), account.getName(), account.getType(),
					money(pair[0]), money(pair[1]), money(balance)));
			totalDebit = totalDebit.add(pair[0]);
			totalCredit = totalCredit.add(pair[1]);
		}
		return new LedgerDtos.TrialBalanceResponse(start, end, propertyId, rows, money(totalDebit),
				money(totalCredit), totalDebit.compareTo(totalCredit) == 0);
	}

	@Transactional(readOnly = true)
	public LedgerDtos.AccountStatementResponse statement(String accountCode, LocalDate from, LocalDate to,
			UserPrincipal principal) {
		requireLedgerRead(principal);
		LedgerAccount account = accountRepository.findByCode(accountCode)
				.orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Account not found"));
		LocalDate start = from == null ? EARLIEST : from;
		LocalDate end = to == null ? LocalDate.now() : to;
		if (start.isAfter(end)) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "The start date must be on or before the end date");
		}

		List<JournalEntry> before = entryRepository
				.findAllByEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(EARLIEST, start.minusDays(1));
		BigDecimal opening = signed(account.getType(), BigDecimal.ZERO, BigDecimal.ZERO);
		if (!before.isEmpty()) {
			List<UUID> ids = before.stream().map(JournalEntry::getId).toList();
			for (JournalLine line : lineRepository.findAllByAccountIdAndEntryIdIn(account.getId(), ids)) {
				opening = opening.add(signed(account.getType(), line.getDebit(), line.getCredit()));
			}
		}

		List<JournalEntry> entries = entryRepository
				.findAllByEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(start, end);
		Map<UUID, JournalEntry> entryById = new HashMap<>();
		entries.forEach(entry -> entryById.put(entry.getId(), entry));
		BigDecimal running = opening;
		List<LedgerDtos.StatementRow> rows = new ArrayList<>();
		if (!entries.isEmpty()) {
			List<UUID> ids = entries.stream().map(JournalEntry::getId).toList();
			List<JournalLine> lines = lineRepository.findAllByAccountIdAndEntryIdIn(account.getId(), ids);
			lines.sort(Comparator
					.comparing((JournalLine line) -> entryById.get(line.getEntryId()).getEntryDate())
					.thenComparing(line -> entryById.get(line.getEntryId()).getCreatedAt()));
			for (JournalLine line : lines) {
				running = running.add(signed(account.getType(), line.getDebit(), line.getCredit()));
				JournalEntry entry = entryById.get(line.getEntryId());
				rows.add(new LedgerDtos.StatementRow(entry.getEntryNo(), entry.getEntryDate(),
						line.getDescription() == null ? entry.getMemo() : line.getDescription(),
						money(line.getDebit()), money(line.getCredit()), money(running)));
			}
		}
		return new LedgerDtos.AccountStatementResponse(account.getCode(), account.getName(), account.getType(),
				start, end, money(opening), money(running), rows);
	}

	/** Entries in a date range for exports and the FY summary. */
	@Transactional(readOnly = true)
	public List<JournalEntry> entries(LocalDate from, LocalDate to, UUID propertyId) {
		return propertyId == null
				? entryRepository.findAllByEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(from, to)
				: entryRepository.findAllByPropertyIdAndEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(
						propertyId, from, to);
	}

	@Transactional(readOnly = true)
	public List<JournalLine> linesFor(List<JournalEntry> entries) {
		if (entries.isEmpty()) {
			return List.of();
		}
		return lineRepository.findAllByEntryIdInOrderByCreatedAtAsc(
				entries.stream().map(JournalEntry::getId).toList());
	}

	@Transactional(readOnly = true)
	public Map<UUID, LedgerAccount> accountsById(List<JournalLine> lines) {
		Map<UUID, LedgerAccount> accounts = new LinkedHashMap<>();
		for (LedgerAccount account : accountRepository.findAllByOrderByCodeAsc()) {
			accounts.put(account.getId(), account);
		}
		return accounts;
	}

	/** Net movement on an account for a period, in the account's normal direction. */
	@Transactional(readOnly = true)
	public BigDecimal balance(String accountCode, LocalDate from, LocalDate to, UUID propertyId) {
		LedgerAccount account = requireAccount(accountCode);
		List<JournalEntry> entries = entries(from, to, propertyId);
		if (entries.isEmpty()) {
			return BigDecimal.ZERO;
		}
		List<UUID> ids = entries.stream().map(JournalEntry::getId).toList();
		BigDecimal balance = BigDecimal.ZERO;
		for (JournalLine line : lineRepository.findAllByAccountIdAndEntryIdIn(account.getId(), ids)) {
			balance = balance.add(signed(account.getType(), line.getDebit(), line.getCredit()));
		}
		return money(balance);
	}

	// ---- Periods -------------------------------------------------------

	@Transactional(readOnly = true)
	public List<LedgerDtos.PeriodResponse> periods(UserPrincipal principal) {
		requireLedgerRead(principal);
		return periodRepository.findAllByOrderByStartOnDesc().stream().map(LedgerService::period).toList();
	}

	@Transactional
	public LedgerDtos.PeriodResponse createPeriod(LedgerDtos.CreatePeriodRequest request, UserPrincipal principal) {
		requireLedgerClose(principal);
		if (request.startOn().isAfter(request.endOn())) {
			throw ApiException.badRequest("INVALID_PERIOD", "The period start must be on or before its end");
		}
		String label = request.label().trim();
		if (periodRepository.existsByLabel(label)) {
			throw ApiException.conflict("PERIOD_EXISTS", "A period named " + label + " already exists");
		}
		AccountingPeriod period = new AccountingPeriod();
		period.setLabel(label);
		period.setStartOn(request.startOn());
		period.setEndOn(request.endOn());
		period.setStatus(AccountingPeriodStatus.OPEN);
		periodRepository.save(period);
		auditService.record("ledger.period_created", "AccountingPeriod", period.getId(), null,
				Map.of("label", label, "startOn", request.startOn(), "endOn", request.endOn()));
		return period(period);
	}

	@Transactional
	public LedgerDtos.PeriodResponse closePeriod(UUID periodId, UserPrincipal principal) {
		requireLedgerClose(principal);
		AccountingPeriod period = periodRepository.findById(periodId)
				.orElseThrow(() -> ApiException.notFound("PERIOD_NOT_FOUND", "Accounting period not found"));
		if (period.getStatus() == AccountingPeriodStatus.CLOSED) {
			return period(period);
		}
		period.setStatus(AccountingPeriodStatus.CLOSED);
		period.setClosedBy(principal.id());
		period.setClosedAt(java.time.Instant.now());
		periodRepository.save(period);
		auditService.record("ledger.period_closed", "AccountingPeriod", period.getId(), null,
				Map.of("label", period.getLabel(), "endOn", period.getEndOn()));
		return period(period);
	}

	@Transactional
	public LedgerDtos.PeriodResponse reopenPeriod(UUID periodId, UserPrincipal principal) {
		requireLedgerClose(principal);
		AccountingPeriod period = periodRepository.findById(periodId)
				.orElseThrow(() -> ApiException.notFound("PERIOD_NOT_FOUND", "Accounting period not found"));
		period.setStatus(AccountingPeriodStatus.OPEN);
		period.setClosedBy(null);
		period.setClosedAt(null);
		periodRepository.save(period);
		auditService.record("ledger.period_reopened", "AccountingPeriod", period.getId(), null,
				Map.of("label", period.getLabel()));
		return period(period);
	}

	private void guardPeriod(LocalDate date) {
		periodRepository.findFirstByStartOnLessThanEqualAndEndOnGreaterThanEqual(date, date)
				.filter(period -> period.getStatus() == AccountingPeriodStatus.CLOSED)
				.ifPresent(period -> {
					throw ApiException.conflict("PERIOD_CLOSED",
							"Accounting period " + period.getLabel() + " is closed; reopen it before posting");
				});
	}

	// ---- Helpers -------------------------------------------------------

	public static BigDecimal money(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
	}

	private static BigDecimal amount(BigDecimal value) {
		return money(value);
	}

	public static BigDecimal signed(AccountType type, BigDecimal debit, BigDecimal credit) {
		BigDecimal d = debit == null ? BigDecimal.ZERO : debit;
		BigDecimal c = credit == null ? BigDecimal.ZERO : credit;
		return type.debitIncreases() ? d.subtract(c) : c.subtract(d);
	}

	private static LedgerDtos.PeriodResponse period(AccountingPeriod period) {
		return new LedgerDtos.PeriodResponse(period.getId(), period.getLabel(), period.getStartOn(),
				period.getEndOn(), period.getStatus(), period.getClosedBy(), period.getClosedAt());
	}

	private void requireLedgerRead(UserPrincipal principal) {
		if (!principal.hasPermission("ledger:read") && !principal.isAdmin()) {
			throw ApiException.forbidden("FORBIDDEN", "Ledger read permission required");
		}
	}

	private void requireLedgerWrite(UserPrincipal principal) {
		if (!principal.hasPermission("ledger:write") && !principal.isAdmin()) {
			throw ApiException.forbidden("FORBIDDEN", "Ledger write permission required");
		}
	}

	private void requireLedgerClose(UserPrincipal principal) {
		if (!principal.hasPermission("ledger:close") && !principal.isAdmin()) {
			throw ApiException.forbidden("FORBIDDEN", "Ledger close permission required");
		}
	}
}
