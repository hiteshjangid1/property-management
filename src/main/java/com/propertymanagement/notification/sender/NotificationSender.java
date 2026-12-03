package com.propertymanagement.notification.sender;

import com.propertymanagement.notification.domain.NotificationChannel;

/**
 * Port for external delivery (email, SMS, WhatsApp). Adapters for SES, a DLT-registered SMS
 * aggregator and the WhatsApp Business API replace the logging adapter without touching callers.
 */
public interface NotificationSender {

	boolean supports(NotificationChannel channel);

	DeliveryResult send(NotificationChannel channel, String address, String subject, String body, String templateId);

	record DeliveryResult(boolean delivered, String error) {

		public static DeliveryResult ok() {
			return new DeliveryResult(true, null);
		}

		public static DeliveryResult failed(String error) {
			return new DeliveryResult(false, error);
		}
	}
}
