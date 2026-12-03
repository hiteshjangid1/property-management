package com.propertymanagement.screening.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Development screening adapter. It returns a stable, clearly-labelled mock report so the consent
 * gate, persistence and UI can be tested without sending PII to a bureau.
 */
@Component
@ConditionalOnProperty(prefix = "app.screening", name = "provider", havingValue = "dummy",
		matchIfMissing = true)
public class DummyTenantScreeningProvider implements TenantScreeningProvider {

	@Override
	public String name() {
		return "dummy";
	}

	@Override
	public Result screen(Request request) {
		return new Result("COMPLETED", 742, "PROCEED",
				"Dummy bureau report for " + request.fullName() + " (no live data used)",
				"DUMMY-SCREEN-" + UUID.randomUUID());
	}
}
