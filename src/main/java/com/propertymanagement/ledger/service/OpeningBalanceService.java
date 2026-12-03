package com.propertymanagement.ledger.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.common.error.BulkValidationException;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.domain.OpeningBalanceImport;
import com.propertymanagement.ledger.repository.LedgerAccountRepository;
import com.propertymanagement.ledger.repository.OpeningBalanceImportRepository;
import com.propertymanagement.ledger.web.dto.OpeningBalanceDtos;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Opening-balance CSV import used for the data-migration dry run. The preview reconciles the
 * trial balance without writing; the post creates one balanced journal entry.
 *
 * <p>Expected headers: {@code accountCode}, {@code debit}, {@code credit}, {@code description}.</p>
 */
@Service
public class OpeningBalanceService {

	private static final int MAX_ROWS = 5000;

	private final OpeningBalanceImportRepository importRepository;
	private final LedgerAccountRepository accountRepository;
	private final LedgerService ledgerService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public OpeningBalanceService(OpeningBalanceImportRepository importRepository,
			LedgerAccountRepository accountRepository, LedgerService ledgerService,
			PropertyService propertyService, AccessService accessService, AuditService auditService) {
		this.importRepository = importRepository;
		this.accountRepository = accountRepository;
		this.ledgerService = ledgerService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public OpeningBalanceDtos.PreviewResponse preview(UUID propertyId, LocalDate asOn, MultipartFile file,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		List<ParsedRow> rows = parse(file);
		return view(propertyId, asOn == null ? defaultAsOn() : asOn, rows);
	}

	@Transactional
	public OpeningBalanceDtos.ImportResponse post(UUID propertyId, LocalDate asOn, MultipartFile file,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate on = asOn == null ? defaultAsOn() : asOn;
		List<ParsedRow> rows = parse(file);
		OpeningBalanceDtos.PreviewResponse preview = view(propertyId, on, rows);
		if (preview.validRows() != preview.totalRows() || !preview.balanced()) {
			throw new BulkValidationException("OPENING_BALANCE_INVALID",
					"Fix the reported rows and balance debits and credits before posting", preview.rows());
		}

		OpeningBalanceImport record = new OpeningBalanceImport();
		record.setPropertyId(propertyId);
		record.setAsOn(on);
		record.setRowCount(rows.size());
		record.setTotalDebit(preview.totalDebit());
		record.setTotalCredit(preview.totalCredit());
		record.setCreatedBy(principal.id());
		importRepository.save(record);

		List<LedgerService.PostingLine> lines = new ArrayList<>();
		for (ParsedRow row : rows) {
			lines.add(new LedgerService.PostingLine(row.accountCode(), row.debit(), row.credit(),
					row.description(), propertyId, null));
		}
		JournalEntry entry = ledgerService.post("OPENING_BALANCE:" + record.getId(), "OPENING_BALANCE",
				record.getId(), on, "Opening balances", propertyId, principal.id(), lines);
		record.setJournalEntryId(entry == null ? null : entry.getId());
		importRepository.save(record);
		auditService.record("opening_balance.posted", "OpeningBalanceImport", record.getId(), null,
				Map.of("rows", rows.size(), "totalDebit", preview.totalDebit(),
						"totalCredit", preview.totalCredit(), "asOn", on.toString()));
		return new OpeningBalanceDtos.ImportResponse(record.getId(), propertyId, on, rows.size(),
				preview.totalDebit(), preview.totalCredit(),
				entry == null ? null : entry.getId(), record.getCreatedAt());
	}

	@Transactional(readOnly = true)
	public List<OpeningBalanceImport> history(UUID propertyId, UserPrincipal principal) {
		if (propertyId == null) {
			accessService.requireAdmin(principal);
			return importRepository.findAllByOrderByCreatedAtDesc();
		}
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return importRepository.findAllByPropertyIdOrderByCreatedAtDesc(propertyId);
	}

	private List<ParsedRow> parse(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw ApiException.badRequest("OPENING_BALANCE_EMPTY", "Choose a non-empty CSV file");
		}
		Map<String, LedgerAccount> accounts = new HashMap<>();
		for (LedgerAccount account : accountRepository.findAll()) {
			accounts.put(account.getCode(), account);
		}
		List<ParsedRow> rows = new ArrayList<>();
		try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
				CSVParser parser = CSVFormat.DEFAULT.builder()
						.setHeader()
						.setSkipHeaderRecord(true)
						.setIgnoreHeaderCase(true)
						.setIgnoreEmptyLines(true)
						.setTrim(true)
						.get()
						.parse(reader)) {
			for (CSVRecord record : parser) {
				if (rows.size() >= MAX_ROWS) {
					throw ApiException.badRequest("OPENING_BALANCE_TOO_LARGE",
							"Import at most " + MAX_ROWS + " rows per file");
				}
				rows.add(parseRow(record, accounts));
			}
		} catch (IOException ex) {
			throw ApiException.badRequest("OPENING_BALANCE_UNREADABLE", "The CSV file could not be read");
		} catch (IllegalArgumentException ex) {
			throw ApiException.badRequest("OPENING_BALANCE_MALFORMED", "The CSV file is malformed");
		}
		if (rows.isEmpty()) {
			throw ApiException.badRequest("OPENING_BALANCE_EMPTY", "The file has no data rows");
		}
		return rows;
	}

	private ParsedRow parseRow(CSVRecord record, Map<String, LedgerAccount> accounts) {
		Map<String, String> values = new HashMap<>();
		record.toMap().forEach((key, value) -> values.put(normalizeHeader(key), value));
		List<String> errors = new ArrayList<>();

		String code = blankToNull(values.containsKey("accountcode")
				? values.get("accountcode") : values.get("account"));
		LedgerAccount account = null;
		if (code == null) {
			errors.add("Account code is required");
		} else {
			account = accounts.get(code);
			if (account == null) {
				errors.add("Unknown account code: " + code);
			}
		}

		BigDecimal debit = parseAmount(values.get("debit"), "Debit", errors);
		BigDecimal credit = parseAmount(values.get("credit"), "Credit", errors);
		if (debit == null) {
			debit = BigDecimal.ZERO;
		}
		if (credit == null) {
			credit = BigDecimal.ZERO;
		}
		if (debit.signum() < 0 || credit.signum() < 0) {
			errors.add("Debit and credit cannot be negative");
		}
		if (debit.signum() > 0 && credit.signum() > 0) {
			errors.add("A row is either a debit or a credit, not both");
		}
		if (debit.signum() == 0 && credit.signum() == 0) {
			errors.add("Enter a debit or a credit");
		}

		return new ParsedRow((int) record.getRecordNumber() + 1, code,
				account == null ? null : account.getName(), debit, credit,
				blankToNull(values.get("description")), errors);
	}

	private OpeningBalanceDtos.PreviewResponse view(UUID propertyId, LocalDate asOn, List<ParsedRow> rows) {
		List<OpeningBalanceDtos.Row> view = rows.stream()
				.map(row -> new OpeningBalanceDtos.Row(row.line(), row.accountCode(), row.accountName(),
						row.debit(), row.credit(), row.description(), row.errors().isEmpty(),
						List.copyOf(row.errors())))
				.toList();
		BigDecimal totalDebit = rows.stream().map(ParsedRow::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal totalCredit = rows.stream().map(ParsedRow::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
		int valid = (int) view.stream().filter(OpeningBalanceDtos.Row::valid).count();
		return new OpeningBalanceDtos.PreviewResponse(propertyId, asOn, view.size(), valid,
				money(totalDebit), money(totalCredit), money(totalDebit).compareTo(money(totalCredit)) == 0,
				view);
	}

	private static BigDecimal parseAmount(String raw, String field, List<String> errors) {
		String value = blankToNull(raw);
		if (value == null) {
			return BigDecimal.ZERO;
		}
		try {
			return new BigDecimal(value.replace(",", ""));
		} catch (NumberFormatException ex) {
			errors.add(field + " must be a number");
			return BigDecimal.ZERO;
		}
	}

	private static String normalizeHeader(String header) {
		return header == null ? "" : header.trim().toLowerCase(Locale.ROOT).replace("_", "");
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static BigDecimal money(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
	}

	private static LocalDate defaultAsOn() {
		LocalDate today = LocalDate.now();
		int startYear = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
		return LocalDate.of(startYear, 4, 1);
	}

	private record ParsedRow(int line, String accountCode, String accountName, BigDecimal debit,
			BigDecimal credit, String description, List<String> errors) {
	}
}
