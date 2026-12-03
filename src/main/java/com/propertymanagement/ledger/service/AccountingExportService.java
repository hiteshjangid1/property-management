package com.propertymanagement.ledger.service;

import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.company.repository.CompanyRepository;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Accounting-package exports. Tally gets the native XML voucher envelope; Zoho Books gets the
 * journal-line CSV its importer accepts. Both read the same immutable journal, so the export can
 * never disagree with the ledger.
 */
@Service
public class AccountingExportService {

	private static final DateTimeFormatter TALLY_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

	private final LedgerService ledgerService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final CompanyRepository companyRepository;

	public AccountingExportService(LedgerService ledgerService, PropertyService propertyService,
			AccessService accessService, CompanyRepository companyRepository) {
		this.ledgerService = ledgerService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.companyRepository = companyRepository;
	}

	@Transactional(readOnly = true)
	public Download tally(UUID propertyId, LocalDate from, LocalDate to, UserPrincipal principal) {
		require(propertyId, principal);
		LocalDate start = from == null ? defaultFrom() : from;
		LocalDate end = to == null ? LocalDate.now() : to;
		List<JournalEntry> entries = ledgerService.entries(start, end, propertyId);
		List<JournalLine> lines = ledgerService.linesFor(entries);
		Map<UUID, LedgerAccount> accounts = ledgerService.accountsById(lines);
		String company = companyRepository.findFirstByOrderByCreatedAtAsc()
				.map(companyProfile -> companyProfile.getLegalName())
				.orElse("Property Management Company");

		StringBuilder xml = new StringBuilder();
		xml.append("<ENVELOPE>\n");
		xml.append("  <HEADER><TALLYREQUEST>Import Data</TALLYREQUEST></HEADER>\n");
		xml.append("  <BODY>\n    <IMPORTDATA>\n      <REQUESTDESC>\n");
		xml.append("        <REPORTNAME>Vouchers</REPORTNAME>\n");
		xml.append("        <STATICVARIABLES><SVCURRENTCOMPANY>").append(escape(company))
				.append("</SVCURRENTCOMPANY></STATICVARIABLES>\n");
		xml.append("      </REQUESTDESC>\n      <REQUESTDATA>\n");
		for (JournalEntry entry : entries) {
			xml.append("        <TALLYMESSAGE xmlns:UDF=\"TallyUDF\">\n");
			xml.append("          <VOUCHER VCHTYPE=\"Journal\" ACTION=\"Create\">\n");
			xml.append("            <DATE>").append(entry.getEntryDate().format(TALLY_DATE)).append("</DATE>\n");
			xml.append("            <NARRATION>").append(escape(nvl(entry.getMemo()))).append("</NARRATION>\n");
			xml.append("            <VOUCHERNUMBER>").append(escape(entry.getEntryNo())).append("</VOUCHERNUMBER>\n");
			xml.append("            <VOUCHERTYPENAME>Journal</VOUCHERTYPENAME>\n");
			for (JournalLine line : lines) {
				if (!line.getEntryId().equals(entry.getId())) {
					continue;
				}
				LedgerAccount account = accounts.get(line.getAccountId());
				BigDecimal debit = money(line.getDebit());
				BigDecimal credit = money(line.getCredit());
				boolean isDebit = debit.signum() > 0;
				BigDecimal amount = isDebit ? debit : credit.negate();
				xml.append("            <ALLLEDGERENTRIES.LIST>\n");
				xml.append("              <LEDGERNAME>").append(escape(account == null ? "Unknown"
						: account.getName())).append("</LEDGERNAME>\n");
				xml.append("              <ISDEEMEDPOSITIVE>").append(isDebit ? "Yes" : "No")
						.append("</ISDEEMEDPOSITIVE>\n");
				xml.append("              <AMOUNT>").append(amount.toPlainString()).append("</AMOUNT>\n");
				xml.append("            </ALLLEDGERENTRIES.LIST>\n");
			}
			xml.append("          </VOUCHER>\n        </TALLYMESSAGE>\n");
		}
		xml.append("      </REQUESTDATA>\n    </IMPORTDATA>\n  </BODY>\n</ENVELOPE>\n");
		return new Download("tally-journal-" + start + "-to-" + end + ".xml", "application/xml",
				xml.toString().getBytes(StandardCharsets.UTF_8));
	}

	@Transactional(readOnly = true)
	public Download zoho(UUID propertyId, LocalDate from, LocalDate to, UserPrincipal principal) {
		require(propertyId, principal);
		LocalDate start = from == null ? defaultFrom() : from;
		LocalDate end = to == null ? LocalDate.now() : to;
		List<JournalEntry> entries = ledgerService.entries(start, end, propertyId);
		List<JournalLine> lines = ledgerService.linesFor(entries);
		Map<UUID, LedgerAccount> accounts = ledgerService.accountsById(lines);
		Map<UUID, JournalEntry> entryById = entries.stream()
				.collect(java.util.stream.Collectors.toMap(JournalEntry::getId, entry -> entry));
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			try (CSVPrinter printer = new CSVPrinter(new OutputStreamWriter(out, StandardCharsets.UTF_8),
					CSVFormat.DEFAULT)) {
				printer.printRecord("Entry Number", "Date", "Account Code", "Account Name", "Description",
						"Debit", "Credit", "Source");
				for (JournalLine line : lines) {
					JournalEntry entry = entryById.get(line.getEntryId());
					LedgerAccount account = accounts.get(line.getAccountId());
					printer.printRecord(entry.getEntryNo(), entry.getEntryDate(),
							account == null ? "" : account.getCode(),
							account == null ? "" : account.getName(),
							line.getDescription(), money(line.getDebit()).toPlainString(),
							money(line.getCredit()).toPlainString(), entry.getSourceType());
				}
			}
			return new Download("zoho-journal-" + start + "-to-" + end + ".csv", "text/csv",
					out.toByteArray());
		} catch (IOException ex) {
			throw ApiException.badRequest("EXPORT_FAILED", "The accounting export could not be written");
		}
	}

	private void require(UUID propertyId, UserPrincipal principal) {
		if (propertyId == null) {
			throw ApiException.badRequest("PROPERTY_REQUIRED", "This export needs a property");
		}
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
	}

	private static LocalDate defaultFrom() {
		LocalDate today = LocalDate.now();
		int startYear = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
		return LocalDate.of(startYear, 4, 1);
	}

	private static BigDecimal money(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
	}

	private static String nvl(String value) {
		return value == null ? "" : value;
	}

	private static String escape(String value) {
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
				.replace("\"", "&quot;");
	}

	public record Download(String fileName, String contentType, byte[] content) {
	}
}
