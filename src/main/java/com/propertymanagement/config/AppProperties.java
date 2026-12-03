package com.propertymanagement.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
		Jwt jwt,
		Bootstrap bootstrap,
		Invitations invitations,
		Security security,
		Cors cors
) {

	public record Jwt(String secret, String issuer, Duration accessTokenTtl) {
	}

	public record Bootstrap(boolean enabled, String adminEmail, String adminPassword, String adminName) {
	}

	public record Invitations(Duration ttl, boolean exposeToken) {
	}

	public record Security(List<String> mfaRequiredRoles) {
	}

	public record Cors(List<String> allowedOrigins) {
	}
}
