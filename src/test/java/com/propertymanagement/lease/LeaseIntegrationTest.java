package com.propertymanagement.lease;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LeaseIntegrationTest extends AbstractIntegrationTest {

	@Test
	void createsDraftLeaseAndReturnsItInThePortfolio() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items[0].status").value("DRAFT"))
				.andExpect(jsonPath("$.items[0].rentAmount").value(25000));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases/" + leaseId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lease.id").value(leaseId.toString()))
				.andExpect(jsonPath("$.lease.agreementType").value("ELEVEN_MONTH"))
				.andExpect(jsonPath("$.parties").isEmpty())
				.andExpect(jsonPath("$.deposit").value(org.hamcrest.Matchers.nullValue()));
	}

	@Test
	void rejectsUnitFromAnotherProperty() throws Exception {
		String admin = loginAdmin();
		UUID propertyA = idOf(createProperty(admin, "Alpha Residency"));
		UUID propertyB = idOf(createProperty(admin, "Beta Residency"));
		UUID unitB = idOf(createUnit(admin, propertyB, "B-101"));

		mvc.perform(post("/api/v1/properties/" + propertyA + "/leases")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(leaseBody(unitB,
								LocalDate.now(), LocalDate.now().plusMonths(11)))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_UNIT"));
	}

	@Test
	void rejectsEndDateBeforeStartDate() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(leaseBody(unitId,
								LocalDate.now(), LocalDate.now().minusDays(1)))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_LEASE_DATES"));
	}

	@Test
	void activationRequiresOwnershipToTotalOneHundredPercent() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "90");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, leaseId, "asha.tenant@example.com", false);

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/activate")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("OWNERSHIP_NOT_BALANCED"));
	}

	@Test
	void activationOccupiesUnitAndLocksTheLeaseTerms() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, leaseId, "asha.tenant@example.com", false);

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/activate")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.signedAt").exists());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units/" + unitId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("OCCUPIED"));

		mvc.perform(put("/api/v1/properties/" + propertyId + "/leases/" + leaseId)
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(leaseBody(unitId,
								LocalDate.now(), LocalDate.now().plusMonths(12)))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("LEASE_NOT_EDITABLE"));
	}

	@Test
	void activationRejectsAnOverlappingActiveLease() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");

		UUID first = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, first, "first.tenant@example.com", false);
		activateLease(admin, propertyId, first);

		UUID second = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, second, "second.tenant@example.com", false);

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + second + "/activate")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UNIT_ALREADY_LEASED"));
	}

	@Test
	void activationRequiresAPrimaryTenant() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/activate")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PRIMARY_TENANT_REQUIRED"));
	}

	@Test
	void terminationReturnsUnitToMakeReady() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, leaseId, "asha.tenant@example.com", false);
		activateLease(admin, propertyId, leaseId);

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/terminate")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "Tenant relocated"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("TERMINATED"))
				.andExpect(jsonPath("$.terminatedReason").value("Tenant relocated"));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units/" + unitId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("MAKE_READY"));
	}

	@Test
	void leaseAccessIsScopedAndPermissioned() throws Exception {
		String admin = loginAdmin();
		UUID propertyA = idOf(createProperty(admin, "Alpha Residency"));
		UUID propertyB = idOf(createProperty(admin, "Beta Residency"));
		UUID unitA = idOf(createUnit(admin, propertyA, "A-101"));
		UUID leaseA = idOf(createLease(admin, propertyA, unitA));

		var manager = createUser(admin, "lease.manager@example.com", Set.of("MANAGER"), Set.of(propertyB));
		String managerToken = acceptInvitation(invitationToken(manager), VALID_PASSWORD);
		mvc.perform(get("/api/v1/properties/" + propertyA + "/leases/" + leaseA)
						.header("Authorization", bearer(managerToken)))
				.andExpect(status().isNotFound());

		var technician = createUser(admin, "lease.tech@example.com", Set.of("TECHNICIAN"),
				Set.of(propertyA));
		String technicianToken = acceptInvitation(invitationToken(technician), VALID_PASSWORD);
		mvc.perform(get("/api/v1/properties/" + propertyA + "/leases/" + leaseA)
						.header("Authorization", bearer(technicianToken)))
				.andExpect(status().isForbidden());
	}

	private Map<String, Object> leaseBody(UUID unitId, LocalDate startOn, LocalDate endOn) {
		Map<String, Object> body = new HashMap<>();
		body.put("unitId", unitId);
		body.put("agreementType", "ELEVEN_MONTH");
		body.put("startOn", startOn.toString());
		body.put("endOn", endOn.toString());
		body.put("rentAmount", 25000);
		return body;
	}
}
