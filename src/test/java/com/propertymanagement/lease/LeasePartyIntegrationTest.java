package com.propertymanagement.lease;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LeasePartyIntegrationTest extends AbstractIntegrationTest {

	@Test
	void addsPrimaryTenantAndMasksKycIdentifiers() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/parties")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(partyBody("PRIMARY_TENANT",
								"masked.tenant@example.com", true, "ABCDE1234F"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.partyRole").value("PRIMARY_TENANT"))
				.andExpect(jsonPath("$.fullName").value("Test Tenant"))
				.andExpect(jsonPath("$.idNumberMasked").value("****1234"))
				.andExpect(jsonPath("$.panMasked").value("****234F"))
				.andExpect(jsonPath("$.policeVerificationStatus").value("VERIFIED"));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/parties")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].idNumberMasked").value("****1234"));
	}

	@Test
	void rejectsASecondPrimaryTenant() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, leaseId, "first.tenant@example.com", false);

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/parties")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(partyBody("PRIMARY_TENANT",
								"second.tenant@example.com", false, "ABCDE1234F"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PRIMARY_TENANT_EXISTS"));
	}

	@Test
	void requiresPanForTenantWhenTdsApplies() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId,
				java.time.LocalDate.now(), java.time.LocalDate.now().plusMonths(11), true,
				new java.math.BigDecimal("50000")));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/parties")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(partyBody("PRIMARY_TENANT",
								"tds.tenant@example.com", false, null))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PAN_REQUIRED_FOR_TDS"));
	}

	@Test
	void requiresEmailToGrantPortalAccess() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		Map<String, Object> body = partyBody("PRIMARY_TENANT", null, true, "ABCDE1234F");

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/parties")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PORTAL_EMAIL_REQUIRED"));
	}

	@Test
	void invitedTenantCanSignInAndSeeOnlyTheirOwnLease() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		UUID partyId = idOf(addPrimaryTenant(admin, propertyId, leaseId,
				"portal.tenant@example.com", true));
		activateLease(admin, propertyId, leaseId);

		MvcResult invite = mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/"
						+ leaseId + "/parties/" + partyId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.invitationToken").isNotEmpty())
				.andReturn();
		String tenant = acceptInvitation(invitationToken(invite), VALID_PASSWORD);

		mvc.perform(get("/api/v1/portal/leases").header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].lease.id").value(leaseId.toString()))
				.andExpect(jsonPath("$[0].lease.status").value("ACTIVE"));

		mvc.perform(get("/api/v1/portal/leases/" + leaseId).header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lease.id").value(leaseId.toString()))
				.andExpect(jsonPath("$.parties[0].email").value("portal.tenant@example.com"));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases/" + leaseId)
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isForbidden());
	}

	@Test
	void disablingPortalAccessHidesTheLease() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		UUID partyId = idOf(addPrimaryTenant(admin, propertyId, leaseId,
				"revoked.tenant@example.com", true));
		activateLease(admin, propertyId, leaseId);

		MvcResult invite = mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/"
						+ leaseId + "/parties/" + partyId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		String tenant = acceptInvitation(invitationToken(invite), VALID_PASSWORD);

		mvc.perform(put("/api/v1/properties/" + propertyId + "/leases/" + leaseId
						+ "/parties/" + partyId)
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(partyBody("PRIMARY_TENANT",
								"revoked.tenant@example.com", false, "ABCDE1234F"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.portalAccess").value(false));

		mvc.perform(get("/api/v1/portal/leases").header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/api/v1/portal/leases/" + leaseId).header("Authorization", bearer(tenant)))
				.andExpect(status().isNotFound());
	}

	@Test
	void managerOutsideThePropertyCannotInvite() throws Exception {
		String admin = loginAdmin();
		UUID propertyA = idOf(createProperty(admin, "Alpha Residency"));
		UUID propertyB = idOf(createProperty(admin, "Beta Residency"));
		UUID unitA = idOf(createUnit(admin, propertyA, "A-101"));
		UUID leaseA = idOf(createLease(admin, propertyA, unitA));
		UUID partyId = idOf(addPrimaryTenant(admin, propertyA, leaseA,
				"scoped.tenant@example.com", true));

		var manager = createUser(admin, "scope.manager@example.com", Set.of("MANAGER"),
				Set.of(propertyB));
		String managerToken = acceptInvitation(invitationToken(manager), VALID_PASSWORD);

		mvc.perform(post("/api/v1/properties/" + propertyA + "/leases/" + leaseA
						+ "/parties/" + partyId + "/invite")
						.header("Authorization", bearer(managerToken)))
				.andExpect(status().isNotFound());
	}

	private Map<String, Object> partyBody(String role, String email, boolean portalAccess, String pan) {
		Map<String, Object> body = new HashMap<>();
		body.put("partyRole", role);
		body.put("fullName", "Test Tenant");
		if (email != null) {
			body.put("email", email);
		}
		body.put("phone", "+91 98765 43210");
		body.put("idType", "AADHAAR");
		body.put("idNumber", "123412341234");
		if (pan != null) {
			body.put("pan", pan);
		}
		body.put("policeVerificationStatus", "VERIFIED");
		body.put("portalAccess", portalAccess);
		return body;
	}
}
