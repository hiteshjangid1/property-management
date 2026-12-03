package com.propertymanagement.esign.service;

import java.math.BigDecimal;
import java.util.UUID;

/** Anti-corruption boundary for an e-stamp provider (SHCIL / state e-stamp portal). */
public interface EStampProvider {

	String name();

	Certificate issue(IssueRequest request);

	record IssueRequest(UUID leaseId, BigDecimal stampDuty, String state, String article,
			String firstParty, String secondParty) {
	}

	record Certificate(String certificateNo, String status, String reference) {
	}
}
