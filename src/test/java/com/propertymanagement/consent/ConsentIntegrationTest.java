package com.propertymanagement.consent;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ConsentIntegrationTest extends AbstractIntegrationTest {

	@Test
	void grantsListsWithdrawsAndRegrantsConsent() throws Exception {
		String admin = loginAdmin();

		UUID consentId = idOf(mvc.perform(post("/api/v1/portal/consents")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"purpose", "DATA_PROCESSING",
								"noticeVersion", "2026-01",
								"channel", "PORTAL"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.purpose").value("DATA_PROCESSING"))
				.andExpect(jsonPath("$.active").value(true))
				.andReturn());

		mvc.perform(post("/api/v1/portal/consents")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"purpose", "DATA_PROCESSING",
								"noticeVersion", "2026-01",
								"channel", "PORTAL"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONSENT_ALREADY_GRANTED"));

		mvc.perform(get("/api/v1/portal/consents").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].noticeVersion").value("2026-01"));

		mvc.perform(post("/api/v1/portal/consents/" + consentId + "/withdraw")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false))
				.andExpect(jsonPath("$.withdrawnAt").exists());

		mvc.perform(post("/api/v1/portal/consents")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"purpose", "DATA_PROCESSING",
								"noticeVersion", "2026-02",
								"channel", "PORTAL"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.noticeVersion").value("2026-02"))
				.andExpect(jsonPath("$.active").value(true));
	}

	@Test
	void consentIsPrivateToTheSignedInUser() throws Exception {
		String admin = loginAdmin();
		UUID consentId = idOf(mvc.perform(post("/api/v1/portal/consents")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"purpose", "MARKETING",
								"noticeVersion", "2026-01",
								"channel", "EMAIL"))))
				.andExpect(status().isCreated())
				.andReturn());

		var manager = createUser(admin, "consent.manager@example.com", Set.of("MANAGER"), Set.of());
		String managerToken = acceptInvitation(invitationToken(manager), VALID_PASSWORD);

		mvc.perform(post("/api/v1/portal/consents/" + consentId + "/withdraw")
						.header("Authorization", bearer(managerToken)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("CONSENT_NOT_FOUND"));

		mvc.perform(get("/api/v1/portal/consents").header("Authorization", bearer(managerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}
}
