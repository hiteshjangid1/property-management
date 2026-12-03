package com.propertymanagement.lease;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LeaseDepositNoticeIntegrationTest extends AbstractIntegrationTest {

	@Test
	void recordsDepositAndComputesTheRefundDeadline() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		LocalDate start = LocalDate.now();
		LocalDate end = start.plusMonths(11);
		UUID leaseId = idOf(createLease(admin, propertyId, unitId, start, end, false,
				BigDecimal.ZERO));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/deposit")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"amountHeld", 50000,
								"receivedOn", start.toString(),
								"reference", "UPI-123"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.amountHeld").value(50000))
				.andExpect(jsonPath("$.status").value("HELD"))
				.andExpect(jsonPath("$.refundDueOn").value(end.plusDays(30).toString()))
				.andExpect(jsonPath("$.reference").value("UPI-123"));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/deposit")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"amountHeld", 10000,
								"receivedOn", start.toString()))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DEPOSIT_EXISTS"));
	}

	@Test
	void activationCreatesTheDepositAndRefundClosesIt() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, leaseId, "deposit.tenant@example.com", false);
		activateLease(admin, propertyId, leaseId);

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/deposit")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.amountHeld").value(50000))
				.andExpect(jsonPath("$.status").value("HELD"));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId
						+ "/deposit/refund")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REFUNDED"))
				.andExpect(jsonPath("$.refundedOn").value(LocalDate.now().toString()));
	}

	@Test
	void tenantNoticeMarksTheLeaseAndWithdrawalRestoresIt() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		UUID partyId = idOf(addPrimaryTenant(admin, propertyId, leaseId,
				"notice.tenant@example.com", true));
		activateLease(admin, propertyId, leaseId);

		MvcResult invite = mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/"
						+ leaseId + "/parties/" + partyId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		String tenant = acceptInvitation(invitationToken(invite), VALID_PASSWORD);

		MvcResult notice = mvc.perform(post("/api/v1/portal/leases/" + leaseId + "/notices")
						.header("Authorization", bearer(tenant))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"kind", "OWNER_NOTICE",
								"effectiveOn", LocalDate.now().plusDays(30).toString(),
								"reason", "Relocating"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.kind").value("TENANT_NOTICE"))
				.andExpect(jsonPath("$.status").value("RECEIVED"))
				.andReturn();
		UUID noticeId = idOf(notice);

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases/" + leaseId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lease.status").value("NOTICE_GIVEN"));

		mvc.perform(post("/api/v1/portal/leases/" + leaseId + "/notices/" + noticeId
						+ "/withdraw")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("WITHDRAWN"));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases/" + leaseId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lease.status").value("ACTIVE"));
	}

	@Test
	void draftLeaseCannotReceiveANotice() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/notices")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"kind", "TENANT_NOTICE",
								"effectiveOn", LocalDate.now().toString()))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("LEASE_NOT_ACTIVE"));
	}
}
