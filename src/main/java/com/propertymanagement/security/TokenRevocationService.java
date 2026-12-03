package com.propertymanagement.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory token denylist. Good enough for a single-instance Phase 0 deployment;
 * replace with Redis when the API runs more than one task.
 */
@Service
public class TokenRevocationService {

	private final Map<String, Instant> revoked = new ConcurrentHashMap<>();

	public void revoke(String jti, Instant expiresAt) {
		if (jti != null && expiresAt != null) {
			revoked.put(jti, expiresAt);
		}
	}

	public boolean isRevoked(String jti) {
		Instant expiresAt = revoked.get(jti);
		if (expiresAt == null) {
			return false;
		}
		if (expiresAt.isBefore(Instant.now())) {
			revoked.remove(jti);
			return false;
		}
		return true;
	}

	public int size() {
		return revoked.size();
	}
}
