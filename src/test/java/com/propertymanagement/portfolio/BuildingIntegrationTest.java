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

class BuildingIntegrationTest extends AbstractIntegrationTest {

	@Test
	void managesBuildings() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/buildings")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"name", "Tower A", "floors", 4, "yearBuilt", 2018))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Tower A"))
				.andExpect(jsonPath("$.floors").value(4))
				.andExpect(jsonPath("$.propertyId").value(propertyId.toString()));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/buildings")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void updatesAndDeletesBuilding() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID buildingId = idOf(createBuilding(admin, propertyId, "Tower A"));

		mvc.perform(put("/api/v1/properties/" + propertyId + "/buildings/" + buildingId)
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"name", "Tower A (North)", "floors", 5, "yearBuilt", 2019))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Tower A (North)"))
				.andExpect(jsonPath("$.floors").value(5));

		mvc.perform(delete("/api/v1/properties/" + propertyId + "/buildings/" + buildingId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/buildings")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void rejectsDuplicateBuildingName() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		createBuilding(admin, propertyId, "Tower A");

		mvc.perform(post("/api/v1/properties/" + propertyId + "/buildings")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("name", "tower a"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BUILDING_EXISTS"));
	}

	@Test
	void buildingWithUnitsCannotBeDeleted() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID buildingId = idOf(createBuilding(admin, propertyId, "Tower A"));
		createUnit(admin, propertyId, "A-101", buildingId);

		mvc.perform(delete("/api/v1/properties/" + propertyId + "/buildings/" + buildingId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BUILDING_IN_USE"));
	}

	@Test
	void scopedManagerCannotSeeAnotherPropertysBuildings() throws Exception {
		String admin = loginAdmin();
		UUID ownProperty = idOf(createProperty(admin, "Alpha Residency"));
		UUID otherProperty = idOf(createProperty(admin, "Beta Residency"));
		createBuilding(admin, otherProperty, "Tower B");

		var created = createUser(admin, "building.manager@example.com", Set.of("MANAGER"), Set.of(ownProperty));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties/" + otherProperty + "/buildings")
						.header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());

		mvc.perform(post("/api/v1/properties/" + otherProperty + "/buildings")
						.header("Authorization", bearer(manager))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("name", "Sneaky Tower"))))
				.andExpect(status().isNotFound());
	}

	@Test
	void technicianCanReadButNotWrite() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		var created = createUser(admin, "building.tech@example.com", Set.of("TECHNICIAN"), Set.of(propertyId));
		String technician = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties/" + propertyId + "/buildings")
						.header("Authorization", bearer(technician)))
				.andExpect(status().isOk());

		mvc.perform(post("/api/v1/properties/" + propertyId + "/buildings")
						.header("Authorization", bearer(technician))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("name", "Nope"))))
				.andExpect(status().isForbidden());
	}
}
