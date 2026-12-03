package com.propertymanagement.portfolio;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OwnerIntegrationTest extends AbstractIntegrationTest {

	@Test
	void managesOwners() throws Exception {
		String admin = loginAdmin();
		UUID ownerId = idOf(createOwner(admin, "Ramesh Kumar"));

		mvc.perform(get("/api/v1/owners/" + ownerId).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.legalName").value("Ramesh Kumar"))
				.andExpect(jsonPath("$.entityType").value("INDIVIDUAL"))
				.andExpect(jsonPath("$.panMasked").value("XXXXX1234F"))
				.andExpect(jsonPath("$.status").value("ACTIVE"));

		mvc.perform(get("/api/v1/owners")
						.param("search", "ramesh")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void updatesOwner() throws Exception {
		String admin = loginAdmin();
		UUID ownerId = idOf(createOwner(admin, "Ramesh Kumar"));

		mvc.perform(put("/api/v1/owners/" + ownerId)
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"entityType", "HUF",
								"legalName", "Ramesh Kumar HUF",
								"pan", "PQRSX6789L",
								"status", "INACTIVE"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.entityType").value("HUF"))
				.andExpect(jsonPath("$.legalName").value("Ramesh Kumar HUF"))
				.andExpect(jsonPath("$.status").value("INACTIVE"))
				.andExpect(jsonPath("$.panMasked").value("XXXXX6789L"));
	}

	@Test
	void deletesOwner() throws Exception {
		String admin = loginAdmin();
		UUID ownerId = idOf(createOwner(admin, "Ramesh Kumar"));

		mvc.perform(delete("/api/v1/owners/" + ownerId).header("Authorization", bearer(admin)))
				.andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/owners/" + ownerId).header("Authorization", bearer(admin)))
				.andExpect(status().isNotFound());
	}

	@Test
	void rejectsInvalidPan() throws Exception {
		String admin = loginAdmin();
		mvc.perform(post("/api/v1/owners")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"entityType", "INDIVIDUAL",
								"legalName", "Bad PAN",
								"pan", "12345"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PAN"));
	}

	@Test
	void ownerWithOwnershipCannotBeDeleted() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Ramesh Kumar"));
		createOwnership(admin, propertyId, ownerId, "100");

		mvc.perform(delete("/api/v1/owners/" + ownerId).header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("OWNER_IN_USE"));
	}

	@Test
	void technicianCannotManageOwners() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		var created = createUser(admin, "owner.tech@example.com", Set.of("TECHNICIAN"), Set.of(propertyId));
		String technician = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/owners").header("Authorization", bearer(technician)))
				.andExpect(status().isOk());

		mvc.perform(post("/api/v1/owners")
						.header("Authorization", bearer(technician))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"entityType", "INDIVIDUAL", "legalName", "Nope"))))
				.andExpect(status().isForbidden());
	}
}
