package com.propertymanagement.billing.service;

import com.propertymanagement.billing.domain.BillingRules;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptStatus;
import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.common.util.IndianFormat;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.notification.NotificationProperties;
import com.propertymanagement.notification.domain.Notification;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class CollectionsService {

	private final ReceiptService receiptService;
	private final InvoiceRepository invoiceRepository;
	private final LeaseRepository leaseRepository;
	private final UnitRepository unitRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final NotificationService notificationService;
	private final NotificationProperties notificationProperties;

	public CollectionsService(ReceiptService receiptService, InvoiceRepository invoiceRepository,
			LeaseRepository leaseRepository, UnitRepository unitRepository, PropertyService propertyService,
			AccessService accessService, NotificationService notificationService,
			NotificationProperties notificationProperties) {
		this.receiptService = receiptService;
		this.invoiceRepository = invoiceRepository;
		this.leaseRepository = leaseRepository;
		this.unitRepository = unitRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.notificationService = notificationService;
		this.notificationProperties = notificationProperties;
	}

	/**
	 * Ranks open invoices for an unapplied receipt: a reference that quotes the invoice number wins,
	 * then an exact amount match, then invoices the receipt fully covers, then partial matches.
	 */
	@Transactional(readOnly = true)
	public List<BillingDtos.MatchSuggestion> suggestions(UUID propertyId, UUID receiptId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Receipt receipt = receiptService.require(propertyId, receiptId);
		if (receipt.getStatus() != ReceiptStatus.CLEARED || receipt.getUnappliedAmount().signum() <= 0) {
			return List.of();
		}
		BigDecimal available = receipt.getUnappliedAmount();
		String reference = receipt.getReference() == null ? "" : receipt.getReference().toUpperCase(Locale.ROOT);
		List<BillingDtos.MatchSuggestion> suggestions = new ArrayList<>();
		for (Invoice invoice : invoiceRepository.findAllByLeaseIdAndStatusInOrderByDueOnAscCreatedAtAsc(
				receipt.getLeaseId(), AllocationService.COLLECTIBLE)) {
			BigDecimal balance = invoice.balance();
			int score;
			String reason;
			String compactNo = invoice.getInvoiceNo().toUpperCase(Locale.ROOT);
			if (!reference.isBlank() && (reference.contains(compactNo)
					|| reference.replaceAll("[^A-Z0-9]", "").contains(compactNo.replaceAll("[^A-Z0-9]", "")))) {
				score = 100;
				reason = "Reference quotes " + invoice.getInvoiceNo();
			} else if (balance.compareTo(available) == 0) {
				score = 90;
				reason = "Amount matches the invoice balance exactly";
			} else if (balance.compareTo(available) < 0) {
				score = 60;
				reason = "Receipt covers the full balance";
			} else {
				score = 40;
				reason = "Partial payment towards the balance";
			}
			suggestions.add(new BillingDtos.MatchSuggestion(BillingDtos.InvoiceResponse.from(invoice),
					available.min(balance), score, reason));
		}
		suggestions.sort(Comparator.comparingInt(BillingDtos.MatchSuggestion::score).reversed()
				.thenComparing(s -> s.invoice().dueOn()));
		return suggestions;
	}

	public record ReminderRunResponse(LocalDate asOf, int dueReminders, int overdueReminders, int messages) {
	}

	/**
	 * Sends rent-due reminders for invoices due within the configured window and overdue notices for
	 * invoices past grace. Each invoice gets one due reminder and at most one overdue notice per day.
	 */
	@Transactional
	public ReminderRunResponse sendRentReminders(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate date = asOf == null ? LocalDate.now() : asOf;
		int window = notificationProperties.getReminderDaysBefore();
		int due = 0;
		int overdue = 0;
		int messages = 0;
		for (Invoice invoice : invoiceRepository.findAllByPropertyIdAndStatusIn(propertyId, AllocationService.COLLECTIBLE)) {
			Lease lease = leaseRepository.findById(invoice.getLeaseId()).orElse(null);
			if (lease == null) {
				continue;
			}
			long daysUntil = ChronoUnit.DAYS.between(date, invoice.getDueOn());
			NotificationEvent event;
			String dedupe;
			if (daysUntil >= 0 && daysUntil <= window) {
				event = NotificationEvent.RENT_DUE_REMINDER;
				dedupe = "rent-due:" + invoice.getId();
			} else if (BillingRules.isLate(invoice.getDueOn(), lease.getGraceDays(), date)) {
				event = NotificationEvent.RENT_OVERDUE;
				dedupe = "rent-overdue:" + invoice.getId() + ":" + date;
			} else {
				continue;
			}
			String unit = unitRepository.findById(invoice.getUnitId()).map(u -> u.getLabel()).orElse("your unit");
			List<Notification> sent = notificationService.notify(event, notificationService.leaseTenants(lease.getId()),
					Map.of("amount", IndianFormat.amount(invoice.balance()), "unit", unit,
							"dueOn", invoice.getDueOn(), "invoiceNo", invoice.getInvoiceNo()),
					"Invoice", invoice.getId(), dedupe);
			if (!sent.isEmpty()) {
				messages += sent.size();
				if (event == NotificationEvent.RENT_DUE_REMINDER) {
					due++;
				} else {
					overdue++;
				}
			}
		}
		return new ReminderRunResponse(date, due, overdue, messages);
	}

	@Transactional(readOnly = true)
	public Receipt requireForPdf(UUID propertyId, UUID receiptId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return receiptService.require(propertyId, receiptId);
	}

	public static void requireSameLease(Receipt receipt, UUID leaseId) {
		if (!receipt.getLeaseId().equals(leaseId)) {
			throw ApiException.notFound("RECEIPT_NOT_FOUND", "Receipt not found");
		}
	}
}
