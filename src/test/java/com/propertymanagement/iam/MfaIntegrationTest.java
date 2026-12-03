package com.propertymanagement.iam;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MfaIntegrationTest extends AbstractIntegrationTest {

	@Test
	void fullEnrollmentFlowEnablesMfaAndRequiresOtpAtLogin() throws Exception {
		MvcResult enroll = mvc.perform(post("/api/v1/auth/mfa/enroll")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.secret").isNotEmpty())
				.andExpect(jsonPath("$.otpauthUri").value(org.hamcrest.Matchers.startsWith("otpauth://totp/")))
				.andExpect(jsonPath("$.enrollmentToken").isNotEmpty())
				.andReturn();

		var node = json.readTree(enroll.getResponse().getContentAsString());
		String secret = node.get("secret").asText();
		String enrollmentToken = node.get("enrollmentToken").asText();
		String code = totpService.code(secret, Instant.now());

		mvc.perform(post("/api/v1/auth/mfa/verify")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"enrollmentToken", enrollmentToken,
								"code", code))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user.mfaEnabled").value(true));

		// Password alone is no longer enough.
		mvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("MFA_REQUIRED"));

		Map<String, Object> withBadOtp = new HashMap<>();
		withBadOtp.put("email", ADMIN_EMAIL);
		withBadOtp.put("password", ADMIN_PASSWORD);
		withBadOtp.put("otp", "000000");
		mvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(withBadOtp)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_OTP"));

		Map<String, Object> withOtp = new HashMap<>();
		withOtp.put("email", ADMIN_EMAIL);
		withOtp.put("password", ADMIN_PASSWORD);
		withOtp.put("otp", totpService.code(secret, Instant.now()));
		mvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(withOtp)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty());
	}

	@Test
	void enrollmentRejectsBadPassword() throws Exception {
		mvc.perform(post("/api/v1/auth/mfa/enroll")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"email", ADMIN_EMAIL, "password", "WrongPassword123"))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void verificationRejectsWrongCode() throws Exception {
		MvcResult enroll = mvc.perform(post("/api/v1/auth/mfa/enroll")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))))
				.andReturn();
		String enrollmentToken = json.readTree(enroll.getResponse().getContentAsString())
				.get("enrollmentToken").asText();

		mvc.perform(post("/api/v1/auth/mfa/verify")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"enrollmentToken", enrollmentToken,
								"code", "000000"))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_OTP"));
	}

	@Test
	void plainTokenCannotBeUsedForEnrollmentVerification() throws Exception {
		String accessToken = loginAdmin();
		mvc.perform(post("/api/v1/auth/mfa/verify")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"enrollmentToken", accessToken,
								"code", "123456"))))
				.andExpect(status().isBadRequest());
	}

	@Test
	void adminCanResetMfaForAnotherUser() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "mfa.user@example.com", java.util.Set.of("LEASING"), java.util.Set.of());
		var userId = idOf(created);

		mvc.perform(post("/api/v1/users/" + userId + "/mfa/reset")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.mfaEnabled").value(false));
	}
}
