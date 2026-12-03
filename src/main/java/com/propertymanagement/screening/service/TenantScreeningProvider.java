package com.propertymanagement.screening.service;

import java.util.UUID;

/** Anti-corruption boundary for a tenant screening bureau (CIBIL / employment verification). */
public interface TenantScreeningProvider {

	String name();

	Result screen(Request request);

	record Request(UUID leaseId, String fullName, String email, String phone, String pan) {
	}

	record Result(String status, Integer score, String recommendation, String summary,
			String reference) {
	}
}
