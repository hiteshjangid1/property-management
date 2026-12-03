package com.propertymanagement.vendor.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.service.LedgerService;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.Vendor;
import com.propertymanagement.vendor.domain.VendorInvoice;
import com.propertymanagement.vendor.domain.VendorInvoiceStatus;
import com.propertymanagement.vendor.repository.VendorInvoiceRepository;
import com.propertymanagement.vendor.repository.VendorRepository;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Vendor invoices, approval, payment and the payables aging report. */
@Service
public class VendorInvoiceService {

	private static final List<VendorInvoiceStatus> OPEN =
			List.of(VendorInvoiceStatus.RECEIVED, VendorInvoiceStatus.APPROVED);

	private final VendorInvoiceRepository invoiceRepository;
	private final VendorRepository vendorRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final LedgerService ledgerService;
	private final AppUserRepository userRepository;
	private final NotificationService notificationService;
	private final AuditService auditService;

	public VendorInvoiceService(VendorInvoiceRepository invoiceRepository, VendorRepository vendorRepository,
			PropertyService propertyService, AccessService accessService, LedgerService ledgerService,
			AppUserRepository userRepository, NotificationService notificationService,
			AuditService auditService) {
		this.invoiceRepository = invoiceRepository;
		this.vendorRepository = vendorRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.ledgerService = ledgerService;
		this.userRepository = userRepository;
		this.notificationService = notificationService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<VendorInvoice> list(UUID propertyId, VendorInvoiceStatus status, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return status == null
				? invoiceRepository.findAllByPropertyIdOrderByInvoiceDateDesc(propertyId)
				: invoiceRepository.findAllByPropertyIdAndStatusInOrderByDueOnAsc(propertyId, List.of(status));
	}

	@Transactional
	public VendorInvoice create(UUID propertyId, UUID vendorId, VendorDtos.CreateInvoiceRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Vendor vendor = vendorRepository.findByIdAndPropertyId(vendorId, propertyId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		return persist(vendor, request, principal == null ? null : principal.id());
	}

	@Transactional
	public VendorInvoice createAsVendor(UUID userId, VendorDtos.CreateInvoiceRequest request) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		if (!vendor.isActive()) {
			throw ApiException.conflict("VENDOR_NOT_ACTIVE", "This vendor is not active");
		}
		return persist(vendor, request, userId);
	}

	private VendorInvoice persist(Vendor vendor, VendorDtos.CreateInvoiceRequest request, UUID actorId) {
		if (invoiceRepository.existsByVendorIdAndInvoiceNoIgnoreCase(vendor.getId(), request.invoiceNo())) {
			throw ApiException.conflict("VENDOR_INVOICE_EXISTS",
					"An invoice with this number already exists for the vendor");
		}
		VendorInvoice invoice = new VendorInvoice();
		invoice.setVendorId(vendor.getId());
		invoice.setPropertyId(vendor.getPropertyId());
		invoice.setWorkOrderId(request.workOrderId());
		invoice.setInvoiceNo(request.invoiceNo().trim());
		invoice.setAmount(request.amount());
		invoice.setGstAmount(request.gstAmount() == null ? BigDecimal.ZERO : request.gstAmount());
		invoice.setTdsAmount(request.tdsAmount() == null ? BigDecimal.ZERO : request.tdsAmount());
		invoice.setInvoiceDate(request.invoiceDate());
		invoice.setDueOn(request.dueOn() == null ? request.invoiceDate().plusDays(30) : request.dueOn());
		invoice.setStatus(VendorInvoiceStatus.RECEIVED);
		invoiceRepository.save(invoice);
		notifyStaff(invoice, vendor, NotificationEvent.VENDOR_INVOICE_SUBMITTED,
				Map.of("invoiceNo", invoice.getInvoiceNo(), "vendor", vendor.getLegalName(),
						"amount", money(invoice.getAmount())));
		auditService.recordAs(actorId, null, "vendor.invoice_submitted", "VendorInvoice", invoice.getId(),
				null, snapshot(invoice));
		return invoice;
	}

	@Transactional
	public VendorInvoice approve(UUID propertyId, UUID invoiceId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		VendorInvoice invoice = requireInvoice(propertyId, invoiceId);
		if (invoice.getStatus() == VendorInvoiceStatus.APPROVED
				|| invoice.getStatus() == VendorInvoiceStatus.PAID) {
			return invoice;
		}
		if (invoice.getStatus() != VendorInvoiceStatus.RECEIVED) {
			throw ApiException.conflict("INVALID_INVOICE_STATE",
					"Only a received invoice can be approved (current status " + invoice.getStatus() + ")");
		}
		BigDecimal payable = invoice.payableAmount();
		var entry = ledgerService.post("VENDOR_INVOICE:" + invoice.getId(), "VENDOR_INVOICE",
				invoice.getId(), invoice.getInvoiceDate(), "Vendor invoice " + invoice.getInvoiceNo(),
				propertyId, principal.id(), List.of(
						LedgerService.PostingLine.debit(AccountCodes.MAINTENANCE_EXPENSE, invoice.getAmount(),
								"Vendor invoice " + invoice.getInvoiceNo(), propertyId, null),
						LedgerService.PostingLine.debit(AccountCodes.GST_INPUT_CREDIT, invoice.getGstAmount(),
								"Input GST on " + invoice.getInvoiceNo(), propertyId, null),
						LedgerService.PostingLine.credit(AccountCodes.VENDOR_PAYABLE, payable,
								"Payable to vendor for " + invoice.getInvoiceNo(), propertyId, null),
						LedgerService.PostingLine.credit(AccountCodes.TDS_PAYABLE, invoice.getTdsAmount(),
								"TDS withheld on " + invoice.getInvoiceNo(), propertyId, null)));
		invoice.setStatus(VendorInvoiceStatus.APPROVED);
		invoice.setJournalEntryId(entry == null ? null : entry.getId());
		invoiceRepository.save(invoice);
		auditService.record("vendor.invoice_approved", "VendorInvoice", invoice.getId(), null,
				Map.of("payable", payable, "journalEntryId",
						entry == null ? "" : entry.getId().toString()));
		return invoice;
	}

	@Transactional
	public VendorInvoice pay(UUID propertyId, UUID invoiceId, VendorDtos.PayInvoiceRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		VendorInvoice invoice = requireInvoice(propertyId, invoiceId);
		if (invoice.getStatus() == VendorInvoiceStatus.PAID) {
			return invoice;
		}
		if (invoice.getStatus() != VendorInvoiceStatus.APPROVED) {
			throw ApiException.conflict("INVOICE_NOT_APPROVED", "Approve the invoice before paying it");
		}
		String method = request.method() == null || request.method().isBlank()
				? "BANK_TRANSFER" : request.method().trim().toUpperCase();
		if (!method.equals("CASH") && (request.reference() == null || request.reference().isBlank())) {
			throw ApiException.badRequest("PAYMENT_REFERENCE_REQUIRED",
					"A UTR or payment reference is required for non-cash payments");
		}
		String creditAccount = method.equals("CASH") ? AccountCodes.CASH : AccountCodes.BANK;
		BigDecimal payable = invoice.payableAmount();
		var entry = ledgerService.post("VENDOR_INVOICE_PAY:" + invoice.getId(), "VENDOR_INVOICE",
				invoice.getId(), request.paidOn(), "Payment of vendor invoice " + invoice.getInvoiceNo(),
				propertyId, principal.id(), List.of(
						LedgerService.PostingLine.debit(AccountCodes.VENDOR_PAYABLE, payable,
								"Pay vendor " + invoice.getInvoiceNo(), propertyId, null),
						LedgerService.PostingLine.credit(creditAccount, payable,
								"Pay vendor " + invoice.getInvoiceNo()
										+ (request.reference() == null ? "" : " ref " + request.reference()),
								propertyId, null)));
		invoice.setStatus(VendorInvoiceStatus.PAID);
		invoice.setPaidOn(request.paidOn());
		if (entry != null) {
			invoice.setJournalEntryId(entry.getId());
		}
		invoiceRepository.save(invoice);
		auditService.record("vendor.invoice_paid", "VendorInvoice", invoice.getId(), null,
				Map.of("paidOn", request.paidOn().toString(), "method", method,
						"reference", request.reference() == null ? "" : request.reference()));
		return invoice;
	}

	@Transactional
	public VendorInvoice cancel(UUID propertyId, UUID invoiceId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		VendorInvoice invoice = requireInvoice(propertyId, invoiceId);
		if (invoice.getStatus() == VendorInvoiceStatus.PAID) {
			throw ApiException.conflict("INVOICE_ALREADY_PAID", "A paid invoice cannot be cancelled");
		}
		invoice.setStatus(VendorInvoiceStatus.CANCELLED);
		invoiceRepository.save(invoice);
		auditService.record("vendor.invoice_cancelled", "VendorInvoice", invoice.getId(), null,
				Map.of("invoiceNo", invoice.getInvoiceNo()));
		return invoice;
	}

	@Transactional(readOnly = true)
	public VendorDtos.PayableAgingResponse aging(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate on = asOf == null ? LocalDate.now() : asOf;
		Map<UUID, AgingBucket> buckets = new TreeMap<>();
		for (VendorInvoice invoice : invoiceRepository
				.findAllByPropertyIdAndStatusInOrderByDueOnAsc(propertyId, OPEN)) {
			BigDecimal amount = invoice.payableAmount();
			AgingBucket bucket = buckets.computeIfAbsent(invoice.getVendorId(),
					key -> new AgingBucket(key, vendorName(key)));
			LocalDate due = invoice.getDueOn() == null ? invoice.getInvoiceDate() : invoice.getDueOn();
			long days = ChronoUnit.DAYS.between(due, on);
			if (days <= 0) {
				bucket.current = bucket.current.add(amount);
			} else if (days <= 30) {
				bucket.days1To30 = bucket.days1To30.add(amount);
			} else if (days <= 60) {
				bucket.days31To60 = bucket.days31To60.add(amount);
			} else if (days <= 90) {
				bucket.days61To90 = bucket.days61To90.add(amount);
			} else {
				bucket.days90Plus = bucket.days90Plus.add(amount);
			}
			bucket.total = bucket.total.add(amount);
		}
		List<VendorDtos.PayableAgingRow> rows = buckets.values().stream()
				.map(bucket -> new VendorDtos.PayableAgingRow(bucket.vendorId, bucket.vendorName,
						money(bucket.current), money(bucket.days1To30), money(bucket.days31To60),
						money(bucket.days61To90), money(bucket.days90Plus), money(bucket.total)))
				.toList();
		BigDecimal total = rows.stream().map(VendorDtos.PayableAgingRow::total)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		return new VendorDtos.PayableAgingResponse(on, rows, money(total));
	}

	@Transactional(readOnly = true)
	public List<VendorInvoice> listForVendor(UUID userId) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		return invoiceRepository.findAllByVendorIdOrderByInvoiceDateDesc(vendor.getId());
	}

	private VendorInvoice requireInvoice(UUID propertyId, UUID invoiceId) {
		return invoiceRepository.findByIdAndPropertyId(invoiceId, propertyId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_INVOICE_NOT_FOUND", "Vendor invoice not found"));
	}

	public String vendorName(UUID vendorId) {
		return vendorRepository.findById(vendorId).map(Vendor::getLegalName).orElse("Vendor");
	}

	private void notifyStaff(VendorInvoice invoice, Vendor vendor, NotificationEvent event,
			Map<String, ?> vars) {
		List<NotificationService.Recipient> recipients = new ArrayList<>();
		for (String role : List.of("ADMIN", "MANAGER", "ACCOUNTANT")) {
			for (AppUser user : userRepository.findAllByRoles_CodeAndStatus(role, UserStatus.ACTIVE)) {
				recipients.add(notificationService.fromUser(user));
			}
		}
		Map<String, Object> values = new LinkedHashMap<>(vars);
		notificationService.notify(event, recipients, values, "VendorInvoice", invoice.getId(),
				event.name() + ":" + invoice.getId());
	}

	private Map<String, Object> snapshot(VendorInvoice invoice) {
		return AuditService.snapshot(
				"vendorId", invoice.getVendorId().toString(),
				"invoiceNo", invoice.getInvoiceNo(),
				"amount", invoice.getAmount(),
				"gstAmount", invoice.getGstAmount(),
				"tdsAmount", invoice.getTdsAmount(),
				"status", invoice.getStatus().name());
	}

	private static BigDecimal money(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(4, java.math.RoundingMode.HALF_UP);
	}

	private static final class AgingBucket {
		private final UUID vendorId;
		private final String vendorName;
		private BigDecimal current = BigDecimal.ZERO;
		private BigDecimal days1To30 = BigDecimal.ZERO;
		private BigDecimal days31To60 = BigDecimal.ZERO;
		private BigDecimal days61To90 = BigDecimal.ZERO;
		private BigDecimal days90Plus = BigDecimal.ZERO;
		private BigDecimal total = BigDecimal.ZERO;

		private AgingBucket(UUID vendorId, String vendorName) {
			this.vendorId = vendorId;
			this.vendorName = vendorName;
		}
	}
}
