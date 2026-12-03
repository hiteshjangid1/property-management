package com.propertymanagement.portfolio;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OwnershipIntegrationTest extends AbstractIntegrationTest {

	@Test
	void sharesSumToHundred() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID first = idOf(createOwner(admin, "Owner One"));
		UUID second = idOf(createOwner(admin, "Owner Two"));

		createOwnership(admin, propertyId, first, "60");
		createOwnership(admin, propertyId, second, "40");

		mvc.perform(get("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].ownerName").value("Owner One"));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/ownerships/summary")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalSharePct").value(100))
				.andExpect(jsonPath("$.balanced").value(true))
				.andExpect(jsonPath("$.shares").value(2));
	}

	@Test
	void rejectsSharesAboveHundred() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID first = idOf(createOwner(admin, "Owner One"));
		UUID second = idOf(createOwner(admin, "Owner Two"));
		createOwnership(admin, propertyId, first, "60");

		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(ownershipBody(second, "50", LocalDate.now().minusMonths(1),
								null))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("OWNERSHIP_EXCEEDS_100"));
	}

	@Test
	void rejectsOverlappingShareForSameOwner() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Owner One"));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(ownershipBody(ownerId, "40",
								LocalDate.now().minusMonths(1), LocalDate.now().plusMonths(1)))))
				.andExpect(status().isCreated());

		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(ownershipBody(ownerId, "30", LocalDate.now(), null))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("OWNERSHIP_OVERLAP"));
	}

	@Test
	void effectiveDatedSuccessionIsAllowed() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Owner One"));
		LocalDate today = LocalDate.now();

		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(ownershipBody(ownerId, "100",
								today.minusYears(1), today))))
				.andExpect(status().isCreated());

		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(ownershipBody(ownerId, "100",
								today.plusDays(1), null))))
				.andExpect(status().isCreated());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/ownerships/summary")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balanced").value(true));
	}

	@Test
	void rejectsInactiveOwner() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Inactive Owner"));

		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
						.put("/api/v1/owners/" + ownerId)
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"entityType", "INDIVIDUAL",
								"legalName", "Inactive Owner",
								"status", "INACTIVE"))))
				.andExpect(status().isOk());

		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(ownershipBody(ownerId, "100", LocalDate.now(), null))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("OWNER_INACTIVE"));
	}

	@Test
	void rejectsUnitFromAnotherProperty() throws Exception {
		String admin = loginAdmin();
		UUID propertyA = idOf(createProperty(admin, "Alpha Residency"));
		UUID propertyB = idOf(createProperty(admin, "Beta Residency"));
		UUID ownerId = idOf(createOwner(admin, "Owner One"));
		UUID unitB = idOf(createUnit(admin, propertyB, "B-101"));

		Map<String, Object> body = ownershipBody(ownerId, "100", LocalDate.now(), null);
		body.put("unitId", unitB);
		mvc.perform(post("/api/v1/properties/" + propertyA + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_UNIT"));
	}

	@Test
	void scopedManagerCannotSeeAnotherPropertysOwnership() throws Exception {
		String admin = loginAdmin();
		UUID ownProperty = idOf(createProperty(admin, "Alpha Residency"));
		UUID otherProperty = idOf(createProperty(admin, "Beta Residency"));

		var created = createUser(admin, "ownership.manager@example.com", Set.of("MANAGER"),
				Set.of(ownProperty));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties/" + otherProperty + "/ownerships")
						.header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());
	}

	@Test
	void deletesOwnershipShare() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Owner One"));
		UUID ownershipId = idOf(createShare(admin, propertyId, ownerId, "100"));

		mvc.perform(delete("/api/v1/properties/" + propertyId + "/ownerships/" + ownershipId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	private MvcResult createShare(String token, UUID propertyId, UUID ownerId, String sharePct)
			throws Exception {
		return mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(token))
						.contentType("application/json")
						.content(json.writeValueAsString(ownershipBody(ownerId, sharePct,
								LocalDate.now().minusMonths(1), null))))
				.andExpect(status().isCreated())
				.andReturn();
	}

	private Map<String, Object> ownershipBody(UUID ownerId, String sharePct, LocalDate from, LocalDate to) {
		Map<String, Object> body = new HashMap<>();
		body.put("ownerId", ownerId);
		body.put("sharePct", new BigDecimal(sharePct));
		body.put("effectiveFrom", from.toString());
		if (to != null) {
			body.put("effectiveTo", to.toString());
		}
		return body;
	}
}
