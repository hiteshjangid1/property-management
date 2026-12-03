package com.propertymanagement.portfolio;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UnitIntegrationTest extends AbstractIntegrationTest {

	@Test
	void managesUnitsAndStatus() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID buildingId = idOf(createBuilding(admin, propertyId, "Tower A"));

		UUID unitId = idOf(createUnit(admin, propertyId, "A-101", buildingId));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items[0].status").value("VACANT"))
				.andExpect(jsonPath("$.items[0].marketRent").value(25000));

		mvc.perform(patch("/api/v1/properties/" + propertyId + "/units/" + unitId + "/status")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("status", "OCCUPIED"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("OCCUPIED"));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units/summary")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.OCCUPIED").value(1))
				.andExpect(jsonPath("$.VACANT").value(0));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units")
						.param("status", "VACANT")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(0));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units")
						.param("status", "OCCUPIED")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void updatesAndDeletesUnit() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));

		Map<String, Object> body = unitPayload("A-102");
		body.put("marketRent", 30000);
		mvc.perform(put("/api/v1/properties/" + propertyId + "/units/" + unitId)
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.label").value("A-102"))
				.andExpect(jsonPath("$.marketRent").value(30000));

		mvc.perform(delete("/api/v1/properties/" + propertyId + "/units/" + unitId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void rejectsDuplicateUnitLabel() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		createUnit(admin, propertyId, "A-101");

		mvc.perform(post("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(unitPayload("a-101"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UNIT_EXISTS"));
	}

	@Test
	void rejectsNonPositiveMarketRent() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		Map<String, Object> body = unitPayload("A-101");
		body.put("marketRent", 0);

		mvc.perform(post("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void rejectsBuildingFromAnotherProperty() throws Exception {
		String admin = loginAdmin();
		UUID propertyA = idOf(createProperty(admin, "Alpha Residency"));
		UUID propertyB = idOf(createProperty(admin, "Beta Residency"));
		UUID buildingB = idOf(createBuilding(admin, propertyB, "Tower B"));

		mvc.perform(post("/api/v1/properties/" + propertyA + "/units")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(unitPayload("A-101", buildingB))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_BUILDING"));
	}

	@Test
	void scopedManagerCannotReadUnitOfAnotherProperty() throws Exception {
		String admin = loginAdmin();
		UUID ownProperty = idOf(createProperty(admin, "Alpha Residency"));
		UUID otherProperty = idOf(createProperty(admin, "Beta Residency"));
		UUID otherUnit = idOf(createUnit(admin, otherProperty, "B-101"));

		var created = createUser(admin, "unit.manager@example.com", Set.of("MANAGER"), Set.of(ownProperty));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties/" + otherProperty + "/units/" + otherUnit)
						.header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());

		mvc.perform(get("/api/v1/properties/" + otherProperty + "/units")
						.header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());
	}

	@Test
	void unitLookupIsScopedToPathProperty() throws Exception {
		String admin = loginAdmin();
		UUID propertyA = idOf(createProperty(admin, "Alpha Residency"));
		UUID propertyB = idOf(createProperty(admin, "Beta Residency"));
		UUID unitB = idOf(createUnit(admin, propertyB, "B-101"));

		mvc.perform(get("/api/v1/properties/" + propertyA + "/units/" + unitB)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"));
	}

	@Test
	void unitWithOwnershipCannotBeDeleted() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Unit Owner"));

		Map<String, Object> body = new HashMap<>();
		body.put("ownerId", ownerId);
		body.put("unitId", unitId);
		body.put("sharePct", 100);
		body.put("effectiveFrom", java.time.LocalDate.now().toString());
		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated());

		mvc.perform(delete("/api/v1/properties/" + propertyId + "/units/" + unitId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UNIT_IN_USE"));
	}

	private Map<String, Object> unitPayload(String label) {
		return unitPayload(label, null);
	}

	private Map<String, Object> unitPayload(String label, UUID buildingId) {
		Map<String, Object> body = new HashMap<>();
		body.put("label", label);
		if (buildingId != null) {
			body.put("buildingId", buildingId);
		}
		body.put("beds", 2);
		body.put("baths", 2);
		body.put("sqft", 1000);
		body.put("marketRent", 25000);
		return body;
	}
}
