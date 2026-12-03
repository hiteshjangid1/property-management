package com.propertymanagement.audit;

import com.propertymanagement.audit.repository.AuditEventRepository;
import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditIntegrationTest extends AbstractIntegrationTest {

	@Autowired
	private AuditEventRepository auditEventRepository;

	@Test
	void loginIsAuditedAndChainVerifies() throws Exception {
		String admin = loginAdmin();

		mvc.perform(get("/api/v1/audit-events").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").isNumber())
				.andExpect(jsonPath("$.items").isNotEmpty())
				.andExpect(jsonPath("$.items[0].hash").isNotEmpty())
				.andExpect(jsonPath("$.items[0].requestId").isNotEmpty());

		mvc.perform(get("/api/v1/audit-events/verify").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.valid").value(true));
	}

	@Test
	void failuresAreAudited() throws Exception {
		String admin = loginAdmin();
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
						.post("/api/v1/auth/login")
						.contentType("application/json")
						.content(json.writeValueAsString(java.util.Map.of(
								"email", ADMIN_EMAIL, "password", "WrongPassword123"))))
				.andExpect(status().isUnauthorized());

		mvc.perform(get("/api/v1/audit-events")
						.param("action", "auth.login_failed")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items[0].action").value("auth.login_failed"));
	}

	@Test
	void userChangesAreAudited() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "audited@example.com", Set.of("LEASING"), Set.of());
		var userId = idOf(created);

		mvc.perform(get("/api/v1/audit-events")
						.param("entityType", "User")
						.param("entityId", userId.toString())
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[?(@.action == 'user.created')]").exists());
	}

	@Test
	void tamperingBreaksTheChain() throws Exception {
		String admin = loginAdmin();

		var first = auditEventRepository.findAllByOrderByEventSeqAsc().get(0);
		first.setAfterState("{\"tampered\":true}");
		auditEventRepository.save(first);

		mvc.perform(get("/api/v1/audit-events/verify").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.valid").value(false))
				.andExpect(jsonPath("$.brokenAt").value(first.getId().toString()));
	}

	@Test
	void auditAccessRequiresPermission() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "noaudit@example.com", Set.of("LEASING"), Set.of());
		String leasing = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/audit-events").header("Authorization", bearer(leasing)))
				.andExpect(status().isForbidden());
	}

	@Test
	void accountantCanReadAudit() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "accountant@example.com", Set.of("ACCOUNTANT"), Set.of());
		String accountant = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/audit-events").header("Authorization", bearer(accountant)))
				.andExpect(status().isOk());
	}

	@Test
	void filteringByUnknownActionReturnsEmptyPage() throws Exception {
		String admin = loginAdmin();
		mvc.perform(get("/api/v1/audit-events")
						.param("action", "does.not.exist")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void exportsFilteredEventsAsCsv() throws Exception {
		String admin = loginAdmin();
		createProperty(admin, "Alpha Residency");

		MvcResult result = mvc.perform(get("/api/v1/audit-events/export")
						.param("action", "property.created")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type",
						org.hamcrest.Matchers.containsString("text/csv")))
				.andExpect(header().string("Content-Disposition",
						org.hamcrest.Matchers.containsString("audit-events.csv")))
				.andReturn();

		String csv = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
		assertThat(csv)
				.contains("eventSeq,occurredAt,actorEmail,action")
				.contains("property.created")
				.contains("Alpha Residency");
	}

	@Test
	void exportRequiresAuditPermission() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "noexport@example.com", Set.of("LEASING"), Set.of());
		String leasing = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/audit-events/export").header("Authorization", bearer(leasing)))
				.andExpect(status().isForbidden());
	}
}
