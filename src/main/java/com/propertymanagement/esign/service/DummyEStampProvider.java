package com.propertymanagement.esign.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Development e-stamp adapter. It issues a local certificate number so the lease activation
 * checklist can be exercised without a live state portal.
 */
@Component
@ConditionalOnProperty(prefix = "app.esign", name = "provider", havingValue = "dummy",
		matchIfMissing = true)
public class DummyEStampProvider implements EStampProvider {

	@Override
	public String name() {
		return "dummy";
	}

	@Override
	public Certificate issue(IssueRequest request) {
		return new Certificate("DUMMY-ESTAMP-" + java.util.UUID.randomUUID(), "ISSUED",
				"https://estamp.local/certificates");
	}
}
