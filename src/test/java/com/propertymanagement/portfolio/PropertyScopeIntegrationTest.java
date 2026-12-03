package com.propertymanagement.portfolio;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PropertyScopeIntegrationTest extends AbstractIntegrationTest {

	@Test
	void adminSeesAllProperties() throws Exception {
		String admin = loginAdmin();
		createProperty(admin, "Alpha Residency");
		createProperty(admin, "Beta Residency");

		mvc.perform(get("/api/v1/properties").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(2));
	}

	@Test
	void scopedUserOnlySeesAssignedProperties() throws Exception {
		String admin = loginAdmin();
		UUID alpha = idOf(createProperty(admin, "Alpha Residency"));
		createProperty(admin, "Beta Residency");

		var created = createUser(admin, "scoped.manager@example.com", Set.of("MANAGER"), Set.of(alpha));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties").header("Authorization", bearer(manager)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items[0].id").value(alpha.toString()));
	}

	@Test
	void outOfScopePropertyIsNotFoundNotForbidden() throws Exception {
		String admin = loginAdmin();
		UUID alpha = idOf(createProperty(admin, "Alpha Residency"));
		UUID beta = idOf(createProperty(admin, "Beta Residency"));

		var created = createUser(admin, "scoped.manager2@example.com", Set.of("MANAGER"), Set.of(alpha));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties/" + beta).header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));

		mvc.perform(put("/api/v1/properties/" + beta)
						.header("Authorization", bearer(manager))
						.contentType("application/json")
						.content(json.writeValueAsString(propertyPayload("Hijacked"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
	}

	@Test
	void userWithoutAssignmentsSeesEmptyList() throws Exception {
		String admin = loginAdmin();
		createProperty(admin, "Alpha Residency");

		var created = createUser(admin, "unassigned@example.com", Set.of("TECHNICIAN"), Set.of());
		String technician = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties").header("Authorization", bearer(technician)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(0))
				.andExpect(jsonPath("$.items").isEmpty());
	}

	@Test
	void managerCreatingAPropertyIsAssignedToIt() throws Exception {
		String admin = loginAdmin();
		UUID seed = idOf(createProperty(admin, "Seed Property"));

		var created = createUser(admin, "creator.manager@example.com", Set.of("MANAGER"), Set.of(seed));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		UUID newProperty = idOf(createProperty(manager, "Manager Built Property"));

		mvc.perform(get("/api/v1/properties/" + newProperty).header("Authorization", bearer(manager)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Manager Built Property"));

		mvc.perform(get("/api/v1/properties").header("Authorization", bearer(manager)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(2));
	}

	@Test
	void invalidPinCodeIsRejected() throws Exception {
		String admin = loginAdmin();
		var payload = propertyPayload("Bad PIN");
		payload.put("pinCode", "123");
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
						.post("/api/v1/properties")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(payload)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors.pinCode").exists());
	}

	@Test
	void technicianCannotCreateProperties() throws Exception {
		String admin = loginAdmin();
		UUID alpha = idOf(createProperty(admin, "Alpha Residency"));
		var created = createUser(admin, "tech@example.com", Set.of("TECHNICIAN"), Set.of(alpha));
		String technician = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
						.post("/api/v1/properties")
						.header("Authorization", bearer(technician))
						.contentType("application/json")
						.content(json.writeValueAsString(propertyPayload("Nope"))))
				.andExpect(status().isForbidden());
	}

	private java.util.Map<String, Object> propertyPayload(String name) {
		java.util.Map<String, Object> body = new java.util.HashMap<>();
		body.put("name", name);
		body.put("addressLine1", "12 MG Road");
		body.put("city", "Bengaluru");
		body.put("state", "Karnataka");
		body.put("pinCode", "560038");
		body.put("propertyType", "APARTMENT");
		return body;
	}
}
