package com.propertymanagement.iam.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TotpServiceTest {

	private final TotpService totpService = new TotpService();

	/** RFC 6238 test secret: ASCII "12345678901234567890". */
	private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

	@Test
	void generatesSixDigitCodesMatchingRfcVectors() {
		assertThat(totpService.code(RFC_SECRET, Instant.ofEpochSecond(59))).isEqualTo("287082");
		assertThat(totpService.code(RFC_SECRET, Instant.ofEpochSecond(1111111109))).isEqualTo("081804");
		assertThat(totpService.code(RFC_SECRET, Instant.ofEpochSecond(1234567890))).isEqualTo("005924");
	}

	@Test
	void verifiesCodeWithinOneStepOfDrift() {
		Instant now = Instant.ofEpochSecond(1111111109);
		assertThat(totpService.verify(RFC_SECRET, "081804", now)).isTrue();
		assertThat(totpService.verify(RFC_SECRET, "081804", now.plusSeconds(30))).isTrue();
		assertThat(totpService.verify(RFC_SECRET, "081804", now.minusSeconds(30))).isTrue();
	}

	@Test
	void rejectsCodeOutsideDriftWindow() {
		Instant now = Instant.ofEpochSecond(1111111109);
		assertThat(totpService.verify(RFC_SECRET, "081804", now.plusSeconds(90))).isFalse();
	}

	@Test
	void rejectsMalformedCodes() {
		Instant now = Instant.now();
		assertThat(totpService.verify(RFC_SECRET, null, now)).isFalse();
		assertThat(totpService.verify(RFC_SECRET, "12345", now)).isFalse();
		assertThat(totpService.verify(RFC_SECRET, "abcdef", now)).isFalse();
	}

	@Test
	void generatedSecretsAreBase32AndRoundTrip() {
		String secret = totpService.generateSecret();
		assertThat(secret).matches("[A-Z2-7]{32}");
		String code = totpService.code(secret, Instant.now());
		assertThat(code).matches("\\d{6}");
		assertThat(totpService.verify(secret, code, Instant.now())).isTrue();
	}

	@Test
	void buildOtpauthUriContainsIssuerAndSecret() {
		String uri = totpService.otpauthUri(RFC_SECRET, "user@example.com");
		assertThat(uri).startsWith("otpauth://totp/");
		assertThat(uri).contains("secret=" + RFC_SECRET);
		assertThat(uri).contains("period=30");
		assertThat(uri).contains("digits=6");
	}
}
