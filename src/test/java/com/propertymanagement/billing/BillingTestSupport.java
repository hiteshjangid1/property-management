package com.propertymanagement.billing;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Shared fixtures: an active lease with rent 25,000, maintenance 2,000 and a late-fee policy. */
public abstract class BillingTestSupport extends AbstractIntegrationTest {

	protected static final YearMonth LAST_MONTH = YearMonth.now().minusMonths(1);
	protected static final YearMonth THIS_MONTH = YearMonth.now();

	protected record Fixture(String admin, UUID propertyId, UUID unitId, UUID leaseId, UUID partyId) {
	}

	protected Fixture activeLease(String unitLabel, String tenantEmail, LocalDate startOn) throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Billing Residency " + unitLabel));
		UUID unitId = idOf(createUnit(admin, propertyId, unitLabel));
		UUID ownerId = idOf(createOwner(admin, "Owner " + unitLabel));
		Map<String, Object> share = new HashMap<>();
		share.put("ownerId", ownerId);
		share.put("sharePct", 100);
		share.put("effectiveFrom", startOn.minusYears(1).toString());
		mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(share)))
				.andExpect(status().isCreated());

		Map<String, Object> body = new HashMap<>();
		body.put("unitId", unitId);
		body.put("agreementType", "ELEVEN_MONTH");
		body.put("startOn", startOn.toString());
		body.put("endOn", startOn.plusMonths(11).minusDays(1).toString());
		body.put("rentAmount", 25000);
		body.put("maintenanceCharge", 2000);
		body.put("dueDay", 5);
		body.put("graceDays", 3);
		body.put("lateFeeFlat", 500);
		body.put("lateFeePct", 2);
		body.put("depositAmount", 0);
		UUID leaseId = idOf(mvc.perform(post("/api/v1/properties/" + propertyId + "/leases")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn());
		UUID partyId = idOf(addPrimaryTenant(admin, propertyId, leaseId, tenantEmail, true));
		activateLease(admin, propertyId, leaseId);
		return new Fixture(admin, propertyId, unitId, leaseId, partyId);
	}

	protected Fixture activeLease(String unitLabel, String tenantEmail) throws Exception {
		return activeLease(unitLabel, tenantEmail, LAST_MONTH.atDay(1));
	}

	protected JsonNode rentRun(Fixture f, YearMonth period) throws Exception {
		return body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/rent-runs")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("period", period.toString()))))
				.andExpect(status().isOk())
				.andReturn());
	}

	protected JsonNode recordReceipt(Fixture f, String method, String amount, String reference, String key)
			throws Exception {
		return body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/receipts")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(receiptBody(method, amount, reference, key))))
				.andExpect(status().isCreated())
				.andReturn());
	}

	protected Map<String, Object> receiptBody(String method, String amount, String reference, String key) {
		Map<String, Object> body = new HashMap<>();
		body.put("method", method);
		body.put("amount", new BigDecimal(amount));
		body.put("receivedOn", LocalDate.now().toString());
		if (reference != null) {
			body.put("reference", reference);
		}
		if (key != null) {
			body.put("idempotencyKey", key);
		}
		return body;
	}

	protected String tenantToken(Fixture f) throws Exception {
		MvcResult invite = mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId()
						+ "/parties/" + f.partyId() + "/invite")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn();
		return acceptInvitation(invitationToken(invite), VALID_PASSWORD);
	}

	protected JsonNode body(MvcResult result) throws Exception {
		return json.readTree(result.getResponse().getContentAsString());
	}
}
