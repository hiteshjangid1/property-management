package com.propertymanagement.billing.service;

import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptAllocation;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.repository.ReceiptAllocationRepository;
import com.propertymanagement.common.pdf.SimplePdf;
import com.propertymanagement.common.util.IndianFormat;
import com.propertymanagement.company.domain.Company;
import com.propertymanagement.company.repository.CompanyRepository;
import com.propertymanagement.lease.domain.PartyRole;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.PersonRepository;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import com.propertymanagement.portfolio.repository.UnitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.List;

/** Renders a rent receipt as a one-page PDF with the amount in figures and in words. */
@Service
public class ReceiptPdfService {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.ENGLISH);

	private final CompanyRepository companyRepository;
	private final PropertyRepository propertyRepository;
	private final UnitRepository unitRepository;
	private final LeasePartyRepository partyRepository;
	private final PersonRepository personRepository;
	private final ReceiptAllocationRepository allocationRepository;
	private final InvoiceRepository invoiceRepository;
	private final com.propertymanagement.lease.repository.LeaseRepository leaseRepository;

	public ReceiptPdfService(CompanyRepository companyRepository, PropertyRepository propertyRepository,
			UnitRepository unitRepository, LeasePartyRepository partyRepository, PersonRepository personRepository,
			ReceiptAllocationRepository allocationRepository, InvoiceRepository invoiceRepository,
			com.propertymanagement.lease.repository.LeaseRepository leaseRepository) {
		this.leaseRepository = leaseRepository;
		this.companyRepository = companyRepository;
		this.propertyRepository = propertyRepository;
		this.unitRepository = unitRepository;
		this.partyRepository = partyRepository;
		this.personRepository = personRepository;
		this.allocationRepository = allocationRepository;
		this.invoiceRepository = invoiceRepository;
	}

	@Transactional(readOnly = true)
	public byte[] render(Receipt receipt) {
		Company company = companyRepository.findFirstByOrderByCreatedAtAsc().orElse(null);
		Property property = propertyRepository.findById(receipt.getPropertyId()).orElse(null);
		String unit = leaseRepository.findById(receipt.getLeaseId())
				.flatMap(lease -> unitRepository.findById(lease.getUnitId()))
				.map(found -> found.getLabel())
				.orElse("");
		String tenant = partyRepository.findAllByLeaseIdAndPartyRoleIn(receipt.getLeaseId(),
						List.of(PartyRole.PRIMARY_TENANT)).stream()
				.findFirst()
				.flatMap(party -> personRepository.findById(party.getPersonId()))
				.map(person -> person.getFullName())
				.orElse("Tenant");

		SimplePdf pdf = new SimplePdf();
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
		y -= 14;
		pdf.text(50, y, 14, true, "RENT RECEIPT");
		pdf.textRight(545, y, 10, true, receipt.getReceiptNo());
		y -= 8;
		pdf.line(50, y, 545, y);
		y -= 22;

		y = row(pdf, y, "Date", DATE.format(receipt.getReceivedOn()));
		y = row(pdf, y, "Received from", tenant);
		y = row(pdf, y, "Property", property == null ? "" : property.getName()
				+ (unit.isBlank() ? "" : ", Unit " + unit));
		if (property != null) {
			y = row(pdf, y, "Address", property.getAddressLine1() + ", " + property.getCity() + " "
					+ property.getPinCode());
		}
		y = row(pdf, y, "Payment method", receipt.getMethod().name().replace('_', ' ')
				+ (receipt.getReference() == null ? "" : " (" + receipt.getReference() + ")"));
		y = row(pdf, y, "Amount", "Rs. " + IndianFormat.amount(receipt.getAmount()));
		y = row(pdf, y, "In words", IndianFormat.rupeesInWords(receipt.getAmount()));
		y -= 10;

		List<ReceiptAllocation> allocations = allocationRepository.findAllByReceiptIdOrderByCreatedAtAsc(receipt.getId());
		if (!allocations.isEmpty()) {
			pdf.text(50, y, 10, true, "Applied to");
			y -= 16;
			for (ReceiptAllocation allocation : allocations) {
				Invoice invoice = invoiceRepository.findById(allocation.getInvoiceId()).orElse(null);
				String label = invoice == null ? allocation.getInvoiceId().toString()
						: invoice.getInvoiceNo() + (invoice.getPeriodStart() == null ? ""
								: " (" + invoice.getPeriodStart().getMonth().getDisplayName(java.time.format.TextStyle.SHORT,
										java.util.Locale.ENGLISH) + " " + invoice.getPeriodStart().getYear() + ")");
				pdf.text(60, y, 10, false, label + (allocation.isReversed() ? "  [reversed]" : ""));
				pdf.textRight(545, y, 10, false, "Rs. " + IndianFormat.amount(allocation.getAmount()));
				y -= 14;
			}
		}
		if (receipt.getUnappliedAmount().signum() > 0) {
			pdf.text(60, y, 10, false, "Held as credit / advance");
			pdf.textRight(545, y, 10, false, "Rs. " + IndianFormat.amount(receipt.getUnappliedAmount()));
			y -= 14;
		}
		if (receipt.getStatus() != ReceiptStatus.CLEARED) {
			y -= 10;
			pdf.text(50, y, 14, true, receipt.getStatus().name() + " - " + nullToEmpty(receipt.getReversalReason()));
			y -= 18;
		}

		y -= 40;
		pdf.text(50, y, 8, false, "Residential rent is exempt from GST. This is a computer-generated receipt.");
		if (company != null && company.getSignatoryName() != null) {
			pdf.textRight(545, y + 20, 10, true, company.getSignatoryName());
			if (company.getSignatoryDesignation() != null) {
				pdf.textRight(545, y + 8, 9, false, company.getSignatoryDesignation());
			}
		}
		return pdf.toBytes();
	}

	private float row(SimplePdf pdf, float y, String label, String value) {
		pdf.text(50, y, 10, true, label);
		pdf.text(170, y, 10, false, value);
		return y - 16;
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}
}
