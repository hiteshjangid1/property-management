package com.propertymanagement.payments.web;

import com.propertymanagement.payments.gateway.GatewayWebhookService;
import com.propertymanagement.payments.gateway.GatewayWebhookStatus;
import com.propertymanagement.payments.web.dto.GatewayDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class GatewayWebhookController {

	private final GatewayWebhookService webhookService;

	public GatewayWebhookController(GatewayWebhookService webhookService) {
		this.webhookService = webhookService;
	}

	@PostMapping("/webhooks/gateway/{provider}")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public GatewayDtos.WebhookResponse receive(@PathVariable String provider,
			@RequestBody(required = false) String body,
			@RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
			@RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
		return GatewayDtos.WebhookResponse.from(
				webhookService.handle(provider, body == null ? "" : body, signature, eventId));
	}

	@GetMapping("/gateway-events")
	@PreAuthorize("hasAuthority('finance:read')")
	public List<GatewayDtos.EventResponse> list(@RequestParam(required = false) GatewayWebhookStatus status) {
		return webhookService.list(status).stream().map(GatewayDtos.EventResponse::from).toList();
	}

	@PostMapping("/gateway-events/{id}/reconcile")
	@PreAuthorize("hasAuthority('finance:write')")
	public GatewayDtos.EventResponse reconcile(@PathVariable UUID id,
			@Valid @RequestBody(required = false) GatewayDtos.ReconcileRequest request) {
		return GatewayDtos.EventResponse.from(
				webhookService.reconcile(id, request == null ? null : request.note()));
	}
}
