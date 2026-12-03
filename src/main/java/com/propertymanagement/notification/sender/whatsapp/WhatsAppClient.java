package com.propertymanagement.notification.sender.whatsapp;

import java.util.List;

/** Port for WhatsApp Business template delivery. */
public interface WhatsAppClient {

	Result send(String to, String templateName, String languageCode, List<String> parameters);

	record Result(boolean delivered, String messageId, String error) {

		public static Result ok(String messageId) {
			return new Result(true, messageId, null);
		}

		public static Result failed(String error) {
			return new Result(false, null, error);
		}
	}
}
