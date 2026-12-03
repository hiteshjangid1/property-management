package com.propertymanagement.iam;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthIntegrationTest extends AbstractIntegrationTest {

	@Test
	void loginReturnsTokenAndProfile() throws Exception {
		mvc.perform(post("/api/v1/auth/login")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.user.email").value(ADMIN_EMAIL))
				.andExpect(jsonPath("$.user.roles[0]").value("ADMIN"));
	}

	@Test
	void loginRejectsWrongPassword() throws Exception {
		mvc.perform(post("/api/v1/auth/login")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", ADMIN_EMAIL, "password", "WrongPassword123"))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void loginRejectsUnknownEmailWithoutRevealingIt() throws Exception {
		mvc.perform(post("/api/v1/auth/login")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", "nobody@example.com", "password", "WrongPassword123"))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void unauthenticatedRequestIsRejectedWithProblemJson() throws Exception {
		mvc.perform(get("/api/v1/auth/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void meReturnsPermissions() throws Exception {
		String token = loginAdmin();
		mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.roles[0]").value("ADMIN"));
	}

	@Test
	void logoutRevokesTheToken() throws Exception {
		String token = loginAdmin();
		mvc.perform(post("/api/v1/auth/logout").header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void suspendedUserLosesAccessImmediately() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "manager1@example.com", java.util.Set.of("MANAGER"), java.util.Set.of());
		var userId = idOf(created);
		String managerToken = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(managerToken)))
				.andExpect(status().isOk());

		mvc.perform(post("/api/v1/users/" + userId + "/suspend").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUSPENDED"));

		mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(managerToken)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void invitedUserCannotLoginBeforeAccepting() throws Exception {
		String admin = loginAdmin();
		createUser(admin, "pending@example.com", java.util.Set.of("LEASING"), java.util.Set.of());

		mvc.perform(post("/api/v1/auth/login")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", "pending@example.com", "password", VALID_PASSWORD))))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCOUNT_NOT_ACTIVE"));
	}
}
