package com.propertymanagement.iam;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoleIntegrationTest extends AbstractIntegrationTest {

	@Test
	void adminCanListSeededRoles() throws Exception {
		String admin = loginAdmin();
		mvc.perform(get("/api/v1/roles").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(5))
				.andExpect(jsonPath("$[0].code").value("ACCOUNTANT"))
				.andExpect(jsonPath("$[4].code").value("TECHNICIAN"));
	}

	@Test
	void managerCannotListRoles() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "role.manager@example.com", Set.of("MANAGER"), Set.of());
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/roles").header("Authorization", bearer(manager)))
				.andExpect(status().isForbidden());
	}

	@Test
	void adminRoleCarriesAllPhaseZeroPermissions() throws Exception {
		String admin = loginAdmin();
		var result = mvc.perform(get("/api/v1/roles").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();

		var roles = json.readTree(result.getResponse().getContentAsString());
		var adminRole = java.util.stream.StreamSupport.stream(roles.spliterator(), false)
				.filter(role -> "ADMIN".equals(role.get("code").asText()))
				.findFirst()
				.orElseThrow();
		var permissions = java.util.stream.StreamSupport.stream(adminRole.get("permissions").spliterator(), false)
				.map(node -> node.asText())
				.toList();

		assertThat(permissions).contains(
				"user:read", "user:write", "role:read", "property:read",
				"property:write", "company:read", "company:write", "audit:read");
	}
}
