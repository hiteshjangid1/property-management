package com.propertymanagement.esign.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Development e-sign adapter. It returns a deterministic local envelope and never contacts a
 * provider, which keeps the lease flow testable while the real integration is configured.
 */
@Component
@ConditionalOnProperty(prefix = "app.esign", name = "provider", havingValue = "dummy",
		matchIfMissing = true)
public class DummyESignProvider implements ESignProvider {

	@Override
	public String name() {
		return "dummy";
	}

	@Override
	public Envelope create(CreateRequest request) {
		String envelopeId = "dummy_env_" + UUID.randomUUID();
		return new Envelope(envelopeId, "REQUESTED",
				"https://esign.local/envelopes/" + envelopeId);
	}

	@Override
	public Envelope status(String envelopeId) {
		return new Envelope(envelopeId, "COMPLETED", null);
	}
}
