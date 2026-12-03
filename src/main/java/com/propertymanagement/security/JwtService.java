package com.propertymanagement.security;

import com.propertymanagement.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtService {

	public static final String TYPE_ACCESS = "access";
	public static final String TYPE_MFA_ENROLL = "mfa_enroll";

	private final SecretKey key;
	private final String issuer;
	private final Duration accessTtl;

	public JwtService(AppProperties properties) {
		String secret = properties.jwt().secret();
		byte[] bytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
		if (bytes.length < 32) {
			throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
		}
		this.key = Keys.hmacShaKeyFor(bytes);
		this.issuer = properties.jwt().issuer();
		this.accessTtl = properties.jwt().accessTokenTtl();
	}

	public IssuedToken issueAccessToken(UUID userId) {
		return issue(userId, TYPE_ACCESS, accessTtl);
	}

	public IssuedToken issueMfaEnrollmentToken(UUID userId) {
		return issue(userId, TYPE_MFA_ENROLL, Duration.ofMinutes(10));
	}

	private IssuedToken issue(UUID userId, String type, Duration ttl) {
		Instant now = Instant.now();
		Instant expiresAt = now.plus(ttl);
		String token = Jwts.builder()
				.subject(userId.toString())
				.id(UUID.randomUUID().toString())
				.issuer(issuer)
				.issuedAt(Date.from(now))
				.expiration(Date.from(expiresAt))
				.claim("typ", type)
				.signWith(key)
				.compact();
		return new IssuedToken(token, expiresAt);
	}

	public ParsedToken parse(String token) {
		Claims claims = Jwts.parser()
				.verifyWith(key)
				.requireIssuer(issuer)
				.build()
				.parseSignedClaims(token)
				.getPayload();
		return new ParsedToken(
				UUID.fromString(claims.getSubject()),
				claims.getId(),
				claims.get("typ", String.class),
				claims.getExpiration().toInstant());
	}

	public Duration accessTokenTtl() {
		return accessTtl;
	}

	public record IssuedToken(String token, Instant expiresAt) {
	}

	public record ParsedToken(UUID userId, String jti, String type, Instant expiresAt) {
	}
}
