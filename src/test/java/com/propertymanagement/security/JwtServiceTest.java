package com.propertymanagement.security;

import com.propertymanagement.config.AppProperties;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

	private final JwtService service = new JwtService(properties(
			"unit-test-secret-0123456789abcdefghijklmnop"));

	@Test
	void issuesAndParsesAccessToken() {
		UUID userId = UUID.randomUUID();
		JwtService.IssuedToken issued = service.issueAccessToken(userId);

		JwtService.ParsedToken parsed = service.parse(issued.token());
		assertThat(parsed.userId()).isEqualTo(userId);
		assertThat(parsed.type()).isEqualTo(JwtService.TYPE_ACCESS);
		assertThat(parsed.jti()).isNotBlank();
		assertThat(parsed.expiresAt()).isAfter(java.time.Instant.now());
	}

	@Test
	void distinguishesEnrollmentTokens() {
		JwtService.IssuedToken issued = service.issueMfaEnrollmentToken(UUID.randomUUID());
		assertThat(service.parse(issued.token()).type()).isEqualTo(JwtService.TYPE_MFA_ENROLL);
	}

	@Test
	void everyTokenHasAUniqueId() {
		UUID userId = UUID.randomUUID();
		String first = service.issueAccessToken(userId).token();
		String second = service.issueAccessToken(userId).token();
		assertThat(first).isNotEqualTo(second);
		assertThat(service.parse(first).jti()).isNotEqualTo(service.parse(second).jti());
	}

	@Test
	void rejectsTamperedToken() {
		String token = service.issueAccessToken(UUID.randomUUID()).token();
		String tampered = token.substring(0, token.length() - 2) + "aa";
		assertThatThrownBy(() -> service.parse(tampered)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsTokenSignedWithAnotherSecret() {
		JwtService other = new JwtService(properties(
				"another-secret-0123456789abcdefghijklmnop"));
		String token = other.issueAccessToken(UUID.randomUUID()).token();
		assertThatThrownBy(() -> service.parse(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsShortSecrets() {
		assertThatThrownBy(() -> new JwtService(properties("too-short")))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("at least 32 bytes");
	}

	private static AppProperties properties(String secret) {
		return new AppProperties(
				new AppProperties.Jwt(secret, "property-management", Duration.ofMinutes(15)),
				new AppProperties.Bootstrap(false, "admin@example.com", "ChangeMe123!", "Admin"),
				new AppProperties.Invitations(Duration.ofHours(72), true),
				new AppProperties.Security(List.of()),
				new AppProperties.Cors(List.of("http://localhost:3000")));
	}
}
