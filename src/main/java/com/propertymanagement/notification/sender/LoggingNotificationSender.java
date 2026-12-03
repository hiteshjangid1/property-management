package com.propertymanagement.notification.sender;

import com.propertymanagement.notification.domain.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Development adapter: logs instead of sending. Every message is still recorded in the outbox table. */
@Component
@Order(100)
public class LoggingNotificationSender implements NotificationSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingNotificationSender.class);

	@Override
	public boolean supports(NotificationChannel channel) {
		return channel != NotificationChannel.IN_APP;
	}

	@Override
	public DeliveryResult send(NotificationChannel channel, String address, String subject, String body,
			String templateId) {
		log.info("[{}] to={} template={} subject={}", channel, mask(address), templateId, subject);
		return DeliveryResult.ok();
	}

	private String mask(String address) {
		if (address == null || address.length() <= 4) {
			return "****";
		}
		return "****" + address.substring(address.length() - 4);
	}
}
