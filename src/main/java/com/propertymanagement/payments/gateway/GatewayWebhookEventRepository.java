package com.propertymanagement.payments.gateway;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GatewayWebhookEventRepository extends JpaRepository<GatewayWebhookEvent, UUID> {

	List<GatewayWebhookEvent> findAllByOrderByReceivedAtDesc();

	List<GatewayWebhookEvent> findAllByStatusOrderByReceivedAtDesc(GatewayWebhookStatus status);

	boolean existsByProviderAndGatewayReferenceAndEventType(String provider, String gatewayReference,
			String eventType);

	java.util.Optional<GatewayWebhookEvent> findFirstByProviderAndGatewayReferenceAndEventTypeOrderByReceivedAtDesc(
			String provider, String gatewayReference, String eventType);
}
