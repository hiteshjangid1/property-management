package com.propertymanagement.notification.sender.whatsapp;

import com.propertymanagement.notification.domain.NotificationChannel;
import com.propertymanagement.notification.sender.NotificationSender;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * WhatsApp Business sender. It is registered ahead of the logging adapter so that, when enabled,
 * WhatsApp messages go to Meta instead of the log. The DLT template map doubles as the WhatsApp
 * template name, which keeps one configuration surface for both channels.
 */
@Component
@Order(0)
@ConditionalOnProperty(prefix = "app.whatsapp", name = "enabled", havingValue = "true")
public class WhatsAppNotificationSender implements NotificationSender {

	private final WhatsAppClient client;
	private final WhatsAppProperties properties;

	public WhatsAppNotificationSender(WhatsAppClient client, WhatsAppProperties properties) {
		this.client = client;
		this.properties = properties;
	}

	@Override
	public boolean supports(NotificationChannel channel) {
		return channel == NotificationChannel.WHATSAPP;
	}

	@Override
	public DeliveryResult send(NotificationChannel channel, String address, String subject, String body,
			String templateId) {
		if (templateId == null || templateId.isBlank()) {
			return DeliveryResult.failed("No WhatsApp template configured for this event");
		}
		WhatsAppClient.Result result = client.send(address, templateId, properties.getLanguageCode(),
				List.of(body == null ? "" : body));
		return result.delivered() ? DeliveryResult.ok() : DeliveryResult.failed(result.error());
	}
}
