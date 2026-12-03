package com.propertymanagement.iam;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SuspensionHandoverIntegrationTest extends AbstractIntegrationTest {

	@Test
	void suspensionRequiresHandoverWhenUserHasProperties() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID managerId = idOf(createUser(admin, "scoped.manager@example.com", Set.of("MANAGER"),
				Set.of(propertyId)));

		mvc.perform(post("/api/v1/users/" + managerId + "/suspend")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("HANDOVER_REQUIRED"));

		mvc.perform(get("/api/v1/users/" + managerId).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INVITED"));
	}

	@Test
	void transfersScopeToActiveSuccessor() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		var leaving = createUser(admin, "handover.leaving@example.com", Set.of("MANAGER"),
				Set.of(propertyId));
		UUID leavingId = idOf(leaving);
		acceptInvitation(invitationToken(leaving), VALID_PASSWORD);

		var successor = createUser(admin, "handover.successor@example.com", Set.of("MANAGER"),
				Set.of());
		UUID successorId = idOf(successor);
		acceptInvitation(invitationToken(successor), VALID_PASSWORD);

		mvc.perform(post("/api/v1/users/" + leavingId + "/suspend")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("handoverToUserId", successorId))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUSPENDED"))
				.andExpect(jsonPath("$.propertyIds.length()").value(0));

		mvc.perform(get("/api/v1/users/" + successorId).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.propertyIds[0]").value(propertyId.toString()));

		mvc.perform(get("/api/v1/audit-events")
						.param("action", "user.scope_transferred")
						.param("entityId", leavingId.toString())
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1));

		mvc.perform(get("/api/v1/audit-events")
						.param("action", "user.scope_received")
						.param("entityId", successorId.toString())
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void suspendsUserWithoutScopeWithoutHandover() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "no.scope@example.com", Set.of("LEASING"), Set.of());
		UUID userId = idOf(created);
		acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(post("/api/v1/users/" + userId + "/suspend")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUSPENDED"));
	}

	@Test
	void rejectsHandoverToInvitedUser() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		var leaving = createUser(admin, "invited.check.leaving@example.com", Set.of("MANAGER"),
				Set.of(propertyId));
		UUID leavingId = idOf(leaving);
		acceptInvitation(invitationToken(leaving), VALID_PASSWORD);
		UUID invitedId = idOf(createUser(admin, "invited.check.successor@example.com",
				Set.of("MANAGER"), Set.of()));

		mvc.perform(post("/api/v1/users/" + leavingId + "/suspend")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("handoverToUserId", invitedId))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("HANDOVER_USER_INACTIVE"));
	}

	@Test
	void rejectsHandoverToUnknownUser() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		var leaving = createUser(admin, "unknown.handover@example.com", Set.of("MANAGER"),
				Set.of(propertyId));
		UUID leavingId = idOf(leaving);
		acceptInvitation(invitationToken(leaving), VALID_PASSWORD);

		mvc.perform(post("/api/v1/users/" + leavingId + "/suspend")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("handoverToUserId", UUID.randomUUID()))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_HANDOVER_USER"));
	}

	@Test
	void rejectsHandoverToSelf() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		var leaving = createUser(admin, "self.handover@example.com", Set.of("MANAGER"),
				Set.of(propertyId));
		UUID leavingId = idOf(leaving);
		acceptInvitation(invitationToken(leaving), VALID_PASSWORD);

		mvc.perform(post("/api/v1/users/" + leavingId + "/suspend")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("handoverToUserId", leavingId))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_HANDOVER_USER"));
	}
}
