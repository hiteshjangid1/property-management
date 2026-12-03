package com.propertymanagement.iam;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserManagementIntegrationTest extends AbstractIntegrationTest {

	@Test
	void listRequiresUserReadPermission() throws Exception {
		String admin = loginAdmin();
		mvc.perform(get("/api/v1/users").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").isNumber());

		var created = createUser(admin, "leasing@example.com", Set.of("LEASING"), Set.of());
		String leasing = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/users").header("Authorization", bearer(leasing)))
				.andExpect(status().isForbidden());
	}

	@Test
	void rejectsDuplicateEmail() throws Exception {
		String admin = loginAdmin();
		createUser(admin, "dup@example.com", Set.of("MANAGER"), Set.of());

		mvc.perform(post("/api/v1/users")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", "DUP@example.com",
								"fullName", "Duplicate",
								"roleCodes", Set.of("MANAGER"),
								"propertyIds", Set.of()))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EMAIL_IN_USE"));
	}

	@Test
	void rejectsUnknownRole() throws Exception {
		String admin = loginAdmin();
		mvc.perform(post("/api/v1/users")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", "badrole@example.com",
								"fullName", "Bad Role",
								"roleCodes", Set.of("WIZARD"),
								"propertyIds", Set.of()))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_ROLE"));
	}

	@Test
	void rejectsUnknownPropertyAssignment() throws Exception {
		String admin = loginAdmin();
		mvc.perform(post("/api/v1/users")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", "badprop@example.com",
								"fullName", "Bad Property",
								"roleCodes", Set.of("MANAGER"),
								"propertyIds", Set.of(java.util.UUID.randomUUID())))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PROPERTY"));
	}

	@Test
	void lastActiveAdminCannotDemoteThemselves() throws Exception {
		String admin = loginAdmin();
		var me = mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		var adminId = idOf(me);

		mvc.perform(put("/api/v1/users/" + adminId + "/access")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"roleCodes", Set.of("MANAGER"),
								"propertyIds", Set.of()))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("LAST_ADMIN"));
	}

	@Test
	void adminCannotSuspendThemselves() throws Exception {
		String admin = loginAdmin();
		var me = mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(admin))).andReturn();
		var adminId = idOf(me);

		mvc.perform(post("/api/v1/users/" + adminId + "/suspend").header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CANNOT_SUSPEND_SELF"));
	}

	@Test
	void secondAdminAllowsDemotionOfTheFirst() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "second.admin@example.com", Set.of("ADMIN"), Set.of());
		acceptInvitation(invitationToken(created), VALID_PASSWORD);

		var me = mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(admin))).andReturn();
		var adminId = idOf(me);

		mvc.perform(put("/api/v1/users/" + adminId + "/access")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"roleCodes", Set.of("MANAGER"),
								"propertyIds", Set.of()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.roles[0]").value("MANAGER"));
	}

	@Test
	void suspendedUserCanBeReactivated() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "suspendable@example.com", Set.of("LEASING"), Set.of());
		var userId = idOf(created);

		mvc.perform(post("/api/v1/users/" + userId + "/suspend").header("Authorization", bearer(admin)))
				.andExpect(status().isOk());

		mvc.perform(post("/api/v1/users/" + userId + "/activate").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE"));
	}

	@Test
	void accessUpdateValidatesRoles() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "updatable@example.com", Set.of("LEASING"), Set.of());
		var userId = idOf(created);

		mvc.perform(put("/api/v1/users/" + userId + "/access")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"roleCodes", Set.of("NOT_A_ROLE"),
								"propertyIds", Set.of()))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_ROLE"));
	}

	@Test
	void managerCannotManageUsers() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "manager.actor@example.com", Set.of("MANAGER"), Set.of());
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(post("/api/v1/users")
						.header("Authorization", bearer(manager))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", "new@example.com",
								"fullName", "New User",
								"roleCodes", Set.of("LEASING"),
								"propertyIds", Set.of()))))
				.andExpect(status().isForbidden());
	}

	@Test
	void creatingUserRequiresEmailAndRole() throws Exception {
		String admin = loginAdmin();
		mvc.perform(post("/api/v1/users")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"email", "not-an-email",
								"fullName", "No Role",
								"roleCodes", Set.of(),
								"propertyIds", Set.of()))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}
}
