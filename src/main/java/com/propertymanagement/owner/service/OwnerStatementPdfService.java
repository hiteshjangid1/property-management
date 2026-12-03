package com.propertymanagement.owner.service;

import com.propertymanagement.common.pdf.SimplePdf;
import com.propertymanagement.common.util.IndianFormat;
import com.propertymanagement.company.domain.Company;
import com.propertymanagement.company.repository.CompanyRepository;
import com.propertymanagement.owner.domain.OwnerStatement;
import com.propertymanagement.owner.domain.StatementLineType;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Renders owner statements and the year-end pack as dependency-free PDFs. */
@Service
public class OwnerStatementPdfService {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

	private final CompanyRepository companyRepository;
	private final OwnerRepository ownerRepository;
	private final PropertyRepository propertyRepository;

	public OwnerStatementPdfService(CompanyRepository companyRepository, OwnerRepository ownerRepository,
			PropertyRepository propertyRepository) {
		this.companyRepository = companyRepository;
		this.ownerRepository = ownerRepository;
		this.propertyRepository = propertyRepository;
	}

	@Transactional(readOnly = true)
	public byte[] render(OwnerStatement statement, List<OwnerPortalDtos.StatementLineResponse> lines) {
		Company company = companyRepository.findFirstByOrderByCreatedAtAsc().orElse(null);
		Owner owner = ownerRepository.findById(statement.getOwnerId()).orElse(null);
		Property property = propertyRepository.findById(statement.getPropertyId()).orElse(null);

		SimplePdf pdf = new SimplePdf();
		float y = header(pdf, company, "OWNER STATEMENT",
				period(statement.getPeriodStart(), statement.getPeriodEnd()));
		y = row(pdf, y, "Owner", owner == null ? "" : owner.getLegalName());
		y = row(pdf, y, "Property", property == null ? "" : property.getName()
				+ (property.getCity() == null ? "" : ", " + property.getCity()));
		y = row(pdf, y, "Period", period(statement.getPeriodStart(), statement.getPeriodEnd())
				+ "   FY " + statement.getFyLabel());
		y = row(pdf, y, "Status", statement.getStatus().name());
		y -= 6;

		y = tableHeader(pdf, y);
		for (OwnerPortalDtos.StatementLineResponse line : lines) {
			if (y < 70) {
				pdf.newPage();
				y = header(pdf, company, "OWNER STATEMENT (continued)",
						period(statement.getPeriodStart(), statement.getPeriodEnd()));
				y = tableHeader(pdf, y);
			}
			y = tableRow(pdf, y, DATE.format(line.lineDate()), label(line.lineType()),
					nullToEmpty(line.description()), line.amount());
		}
		pdf.line(50, y, 545, y);
		y -= 18;

		y = summaryRow(pdf, y, "Gross income", statement.getGrossIncome());
		y = summaryRow(pdf, y, "Expenses", statement.getExpenses().negate());
		y = summaryRow(pdf, y, "Management fee", statement.getManagementFee().negate());
		y = summaryRow(pdf, y, "GST on management fee", statement.getGstOnFee().negate());
		y -= 4;
		y = summaryRow(pdf, y, "Net to owner", statement.getNetToOwner());
		y = summaryRow(pdf, y, "TDS credit (already remitted)", statement.getTdsCredit());
		y -= 16;

		pdf.text(50, y, 9, false,
				"TDS credit is shown for information and is not included in the net remittance.");
		y -= 12;
		pdf.text(50, y, 9, false,
				"Each line is traceable to its source journal entry or document in the owner portal.");
		y -= 30;
		if (company != null && company.getSignatoryName() != null) {
			pdf.textRight(545, y + 18, 10, true, company.getSignatoryName());
			if (company.getSignatoryDesignation() != null) {
				pdf.textRight(545, y + 6, 9, false, company.getSignatoryDesignation());
			}
		}
		return pdf.toBytes();
	}

	@Transactional(readOnly = true)
	public byte[] renderYearEnd(OwnerPortalDtos.YearEndResponse pack) {
		Company company = companyRepository.findFirstByOrderByCreatedAtAsc().orElse(null);
		SimplePdf pdf = new SimplePdf();
		float y = header(pdf, company, "YEAR-END PACK", "FY " + pack.fy() + "   ("
				+ DATE.format(pack.from()) + " to " + DATE.format(pack.to()) + ")");
		y = row(pdf, y, "Owner", pack.ownerName());
		y -= 10;

		pdf.text(50, y, 12, true, "Summary by property");
		y -= 18;
		y = tableHeader(pdf, y, "Property", "Gross income", "Expenses", "Net to owner");
		for (OwnerPortalDtos.PropertyYearEnd property : pack.properties()) {
			if (y < 70) {
				pdf.newPage();
				y = header(pdf, company, "YEAR-END PACK (continued)", "FY " + pack.fy());
				y = tableHeader(pdf, y, "Property", "Gross income", "Expenses", "Net to owner");
			}
			y = moneyRow(pdf, y, nullToEmpty(property.propertyName()), property.grossIncome(),
					property.expenses(), property.netToOwner());
		}
		y -= 12;

		pdf.text(50, y, 12, true, "Income by category");
		y -= 16;
		y = categoryRows(pdf, company, y, pack.fy(), pack.income());
		y -= 10;

		pdf.text(50, y, 12, true, "Expenses by category");
		y -= 16;
		y = categoryRows(pdf, company, y, pack.fy(), pack.expenses());
		y -= 10;

		pdf.text(50, y, 12, true, "TDS credit");
		y -= 16;
		y = summaryRow(pdf, y, "TDS already remitted on the owner's behalf", pack.tdsCredit());
		y -= 12;

		pdf.text(50, y, 12, true, "Payouts");
		y -= 16;
		if (pack.payouts().isEmpty()) {
			pdf.text(60, y, 10, false, "No payouts recorded in this financial year.");
			y -= 16;
		} else {
			for (OwnerPortalDtos.PayoutResponse payout : pack.payouts()) {
				if (y < 70) {
					pdf.newPage();
					y = header(pdf, company, "YEAR-END PACK (continued)", "FY " + pack.fy());
				}
				pdf.text(60, y, 10, false, payout.payoutNo() + "  " + payout.method().name().replace('_', ' ')
						+ "  " + (payout.paidOn() == null ? "" : DATE.format(payout.paidOn()))
						+ (payout.reference() == null ? "" : "  UTR " + payout.reference()));
				pdf.textRight(545, y, 10, false, "Rs. " + IndianFormat.amount(payout.amount()));
				y -= 14;
			}
		}
		y -= 10;

		pdf.text(50, y, 12, true, "Documents");
		y -= 16;
		if (pack.documents().isEmpty()) {
			pdf.text(60, y, 10, false, "No property documents on record.");
			y -= 16;
		} else {
			for (OwnerPortalDtos.DocumentSummary document : pack.documents()) {
				if (y < 70) {
					pdf.newPage();
					y = header(pdf, company, "YEAR-END PACK (continued)", "FY " + pack.fy());
				}
				pdf.text(60, y, 10, false, document.classification().replace('_', ' ') + " - "
						+ document.fileName());
				y -= 14;
			}
		}
		y -= 10;

		pdf.text(50, y, 12, true, "Statements");
		y -= 16;
		for (OwnerPortalDtos.StatementSummary statement : pack.statements()) {
			if (y < 70) {
				pdf.newPage();
				y = header(pdf, company, "YEAR-END PACK (continued)", "FY " + pack.fy());
			}
			pdf.text(60, y, 10, false, nullToEmpty(statement.propertyName()) + "  "
					+ period(statement.periodStart(), statement.periodEnd()) + "  "
					+ statement.status().name());
			pdf.textRight(545, y, 10, false, "Rs. " + IndianFormat.amount(statement.netToOwner()));
			y -= 14;
		}

		y -= 24;
		pdf.text(50, y, 8, false,
				"This pack is computer-generated. Retain it with your tax records for the financial year.");
		return pdf.toBytes();
	}

	private float header(SimplePdf pdf, Company company, String title, String subtitle) {
		float y = 790;
		pdf.text(50, y, 16, true, company == null ? "Property Management" : company.getLegalName());
		y -= 16;
		if (company != null && company.getAddress() != null) {
			pdf.text(50, y, 9, false, company.getAddress());
			y -= 12;
		}
		if (company != null && company.getGstin() != null) {
			pdf.text(50, y, 9, false, "GSTIN: " + company.getGstin());
			y -= 12;
		}
		y -= 12;
		pdf.text(50, y, 14, true, title);
		pdf.textRight(545, y, 10, false, subtitle);
		y -= 8;
		pdf.line(50, y, 545, y);
		return y - 22;
	}

	private float tableHeader(SimplePdf pdf, float y) {
		pdf.text(50, y, 9, true, "Date");
		pdf.text(125, y, 9, true, "Type");
		pdf.text(230, y, 9, true, "Description");
		pdf.textRight(545, y, 9, true, "Amount");
		y -= 6;
		pdf.line(50, y, 545, y);
		return y - 14;
	}

	private float tableHeader(SimplePdf pdf, float y, String first, String second, String third, String fourth) {
		pdf.text(50, y, 9, true, first);
		pdf.text(250, y, 9, true, second);
		pdf.text(370, y, 9, true, third);
		pdf.textRight(545, y, 9, true, fourth);
		y -= 6;
		pdf.line(50, y, 545, y);
		return y - 14;
	}

	private float tableRow(SimplePdf pdf, float y, String date, String type, String description,
			java.math.BigDecimal amount) {
		pdf.text(50, y, 9, false, date);
		pdf.text(125, y, 9, false, type);
		pdf.text(230, y, 9, false, truncate(description, 58));
		pdf.textRight(545, y, 9, false, "Rs. " + IndianFormat.amount(amount));
		return y - 14;
	}

	private float moneyRow(SimplePdf pdf, float y, String property, java.math.BigDecimal income,
			java.math.BigDecimal expenses, java.math.BigDecimal net) {
		pdf.text(50, y, 9, false, truncate(property, 38));
		pdf.text(250, y, 9, false, "Rs. " + IndianFormat.amount(income));
		pdf.text(370, y, 9, false, "Rs. " + IndianFormat.amount(expenses));
		pdf.textRight(545, y, 9, false, "Rs. " + IndianFormat.amount(net));
		return y - 14;
	}

	private float categoryRows(SimplePdf pdf, Company company, float y, String fy,
			List<OwnerPortalDtos.CategoryAmount> rows) {
		if (rows.isEmpty()) {
			pdf.text(60, y, 10, false, "None in this financial year.");
			return y - 16;
		}
		for (OwnerPortalDtos.CategoryAmount row : rows) {
			if (y < 70) {
				pdf.newPage();
				y = header(pdf, company, "YEAR-END PACK (continued)", "FY " + fy);
			}
			pdf.text(60, y, 10, false, row.category());
			pdf.textRight(545, y, 10, false, "Rs. " + IndianFormat.amount(row.amount()));
			y -= 14;
		}
		return y;
	}

	private float row(SimplePdf pdf, float y, String label, String value) {
		pdf.text(50, y, 10, true, label);
		pdf.text(170, y, 10, false, value);
		return y - 16;
	}

	private float summaryRow(SimplePdf pdf, float y, String label, java.math.BigDecimal amount) {
		pdf.text(330, y, 10, true, label);
		pdf.textRight(545, y, 10, false, "Rs. " + IndianFormat.amount(amount));
		return y - 16;
	}

	private static String period(java.time.LocalDate from, java.time.LocalDate to) {
		return DATE.format(from) + " - " + DATE.format(to);
	}

	private static String label(StatementLineType type) {
		return switch (type) {
			case INCOME -> "Income";
			case EXPENSE -> "Expense";
			case MANAGEMENT_FEE -> "Fee";
			case GST -> "GST";
			case TDS -> "TDS";
		};
	}

	private static String truncate(String value, int max) {
		if (value == null) {
			return "";
		}
		return value.length() <= max ? value : value.substring(0, max - 3) + "...";
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}
}
