package com.propertymanagement.esign.service;

import java.util.List;
import java.util.UUID;

/** Anti-corruption boundary for an e-sign provider (Aadhaar eSign / Digio / Leegality). */
public interface ESignProvider {

	String name();

	Envelope create(CreateRequest request);

	Envelope status(String envelopeId);

	record CreateRequest(UUID leaseId, String documentName, List<String> signerEmails) {
	}

	record Envelope(String envelopeId, String status, String signingUrl) {
	}
}
