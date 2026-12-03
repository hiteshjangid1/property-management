package com.propertymanagement.notification.sender.whatsapp;

import com.propertymanagement.notification.domain.NotificationChannel;
import com.propertymanagement.notification.sender.NotificationSender;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WhatsAppNotificationSenderTest {

	@Test
	void supportsOnlyWhatsApp() {
		WhatsAppNotificationSender sender = new WhatsAppNotificationSender(
				new RecordingClient(), new WhatsAppProperties());

		assertThat(sender.supports(NotificationChannel.WHATSAPP)).isTrue();
		assertThat(sender.supports(NotificationChannel.SMS)).isFalse();
		assertThat(sender.supports(NotificationChannel.EMAIL)).isFalse();
		assertThat(sender.supports(NotificationChannel.IN_APP)).isFalse();
	}

	@Test
	void sendsThroughTheTemplateWhenOneIsConfigured() {
		RecordingClient client = new RecordingClient();
		WhatsAppProperties properties = new WhatsAppProperties();
		properties.setLanguageCode("en_IN");
		WhatsAppNotificationSender sender = new WhatsAppNotificationSender(client, properties);

		NotificationSender.DeliveryResult result = sender.send(NotificationChannel.WHATSAPP,
				"+919876543210", "Rent due", "Your rent is due", "rent_due_v1");

		assertThat(result.delivered()).isTrue();
		assertThat(client.sent).hasSize(1);
		assertThat(client.sent.get(0).to()).isEqualTo("+919876543210");
		assertThat(client.sent.get(0).template()).isEqualTo("rent_due_v1");
		assertThat(client.sent.get(0).language()).isEqualTo("en_IN");
		assertThat(client.sent.get(0).parameters()).containsExactly("Your rent is due");
	}

	@Test
	void failsClosedWhenNoTemplateIsConfigured() {
		RecordingClient client = new RecordingClient();
		WhatsAppNotificationSender sender = new WhatsAppNotificationSender(client,
				new WhatsAppProperties());

		NotificationSender.DeliveryResult result = sender.send(NotificationChannel.WHATSAPP,
				"+919876543210", "Rent due", "Your rent is due", null);

		assertThat(result.delivered()).isFalse();
		assertThat(result.error()).contains("template");
		assertThat(client.sent).isEmpty();
	}

	private static final class RecordingClient implements WhatsAppClient {

		private final List<Sent> sent = new ArrayList<>();

		@Override
		public Result send(String to, String templateName, String languageCode, List<String> parameters) {
			sent.add(new Sent(to, templateName, languageCode, parameters));
			return Result.ok("wamid.TEST");
		}
	}

	private record Sent(String to, String template, String language, List<String> parameters) {
	}
}
