package com.propertymanagement.notification.sender.whatsapp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Meta WhatsApp Cloud API adapter. Only created when {@code app.whatsapp.enabled=true}. */
@Component
@ConditionalOnProperty(prefix = "app.whatsapp", name = "enabled", havingValue = "true")
public class GraphWhatsAppClient implements WhatsAppClient {

	private final WhatsAppProperties properties;
	private final ObjectMapper objectMapper;
	private final RestClient restClient;

	public GraphWhatsAppClient(WhatsAppProperties properties, ObjectMapper objectMapper) {
		this.properties = properties;
		this.objectMapper = objectMapper;
		this.restClient = RestClient.builder()
				.baseUrl("https://graph.facebook.com/" + properties.getApiVersion())
				.defaultHeaders(headers -> headers.setBearerAuth(properties.getAccessToken()))
				.build();
	}

	@Override
	public Result send(String to, String templateName, String languageCode, List<String> parameters) {
		if (to == null || to.isBlank() || templateName == null || templateName.isBlank()) {
			return Result.failed("A recipient and template name are required");
		}
		Map<String, Object> template = new LinkedHashMap<>();
		template.put("name", templateName);
		template.put("language", Map.of("code", languageCode == null ? "en" : languageCode));
		if (parameters != null && !parameters.isEmpty()) {
			template.put("components", List.of(Map.of(
					"type", "body",
					"parameters", parameters.stream()
							.map(value -> Map.of("type", "text", "text", value))
							.toList())));
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("messaging_product", "whatsapp");
		body.put("to", to);
		body.put("type", "template");
		body.put("template", template);
		try {
			String response = restClient.post()
					.uri("/{phoneNumberId}/messages", properties.getPhoneNumberId())
					.contentType(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.body(String.class);
			JsonNode node = objectMapper.readTree(response);
			JsonNode messages = node.path("messages");
			String id = messages.isArray() && !messages.isEmpty() ? messages.get(0).path("id").asText() : null;
			return Result.ok(id);
		} catch (RuntimeException ex) {
			return Result.failed(ex.getMessage());
		}
	}
}
