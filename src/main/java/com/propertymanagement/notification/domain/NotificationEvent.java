package com.propertymanagement.notification.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Every outbound message the platform sends. Templates use {@code {name}} placeholders. SMS bodies
 * must match the DLT-registered template exactly, so the SMS channel is only used for an event
 * once its DLT template id is configured.
 */
public enum NotificationEvent {
	RENT_DUE_REMINDER("Rent due on {dueOn}",
			"Dear {name}, rent of Rs. {amount} for {unit} is due on {dueOn}. Invoice {invoiceNo}.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL, NotificationChannel.SMS)),
	RENT_OVERDUE("Rent overdue since {dueOn}",
			"Dear {name}, Rs. {amount} for {unit} was due on {dueOn} and is unpaid. Invoice {invoiceNo}.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL, NotificationChannel.SMS)),
	RECEIPT_ISSUED("Payment received: {receiptNo}",
			"Dear {name}, we received Rs. {amount} on {receivedOn} by {method}. Receipt {receiptNo}.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	RENEWAL_OFFERED("Renewal offer for {unit}",
			"Dear {name}, your lease for {unit} can be renewed from {startOn} to {endOn} at Rs. {amount} per month."
					+ " Please respond by {respondBy}.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	WORK_ORDER_ASSIGNED("Work order {workOrderNo} assigned",
			"{title} at {unit} ({priority}) is assigned to you. Respond by {slaDueAt}.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	WORK_ORDER_UPDATED("Work order {workOrderNo}: {status}",
			"Your request \"{title}\" is now {status}. {note}",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	WORK_ORDER_ESCALATED("SLA breached: {workOrderNo}",
			"{title} at {unit} ({priority}) missed its SLA of {slaDueAt}. Escalation level {level}.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	OWNER_EXPENSE_APPROVAL_REQUESTED("Expense approval needed: {amount}",
			"Dear {name}, repair {workOrderNo} at {property} for Rs. {amount} needs your approval in the owner portal.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	VENDOR_WORK_ORDER_ASSIGNED("Work order {workOrderNo} offered",
			"Dear {name}, work order {workOrderNo} ({title}) at {unit} is offered to you. Accept or decline it in the vendor portal.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	VENDOR_QUOTE_REQUESTED("Quote requested for {workOrderNo}",
			"Dear {name}, please submit a quote for {workOrderNo} ({title}) at {unit}.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	VENDOR_QUOTE_SUBMITTED("Quote received for {workOrderNo}",
			"{vendor} submitted a quote of Rs. {amount} for {workOrderNo} ({title}).",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	VENDOR_INVOICE_SUBMITTED("Vendor invoice {invoiceNo}",
			"{vendor} submitted invoice {invoiceNo} for Rs. {amount}. Approve it before payment.",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL)),
	GRIEVANCE_UPDATED("Grievance {reference}: {status}",
			"Dear {name}, your grievance {reference} is now {status}. {note}",
			EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.EMAIL));

	private final String subjectTemplate;
	private final String bodyTemplate;
	private final Set<NotificationChannel> defaultChannels;

	NotificationEvent(String subjectTemplate, String bodyTemplate, Set<NotificationChannel> defaultChannels) {
		this.subjectTemplate = subjectTemplate;
		this.bodyTemplate = bodyTemplate;
		this.defaultChannels = defaultChannels;
	}

	public String subjectTemplate() {
		return subjectTemplate;
	}

	public String bodyTemplate() {
		return bodyTemplate;
	}

	public Set<NotificationChannel> defaultChannels() {
		return EnumSet.copyOf(defaultChannels);
	}
}
