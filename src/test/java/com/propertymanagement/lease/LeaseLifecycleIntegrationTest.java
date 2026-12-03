package com.propertymanagement.lease;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LeaseLifecycleIntegrationTest extends BillingTestSupport {

	@Test
	void signatureCanBeSentAndVoided() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Signature Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "S-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		addPrimaryTenant(admin, propertyId, leaseId, "signature.tenant@example.com", true);

		String base = "/api/v1/properties/" + propertyId + "/leases/" + leaseId;
		mvc.perform(post(base + "/send-for-signature").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING_SIGNATURE"))
				.andExpect(jsonPath("$.sentForSignatureAt").isNotEmpty());

		mvc.perform(post(base + "/revert-to-draft").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DRAFT"));
	}

	@Test
	void rentRevisionAppliesFromItsEffectiveMonth() throws Exception {
		Fixture f = activeLease("L-201", "amend.tenant@example.com");
		String base = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId();

		Map<String, Object> body = new HashMap<>();
		body.put("effectiveOn", THIS_MONTH.atDay(1).toString());
		body.put("rentAmount", 30000);
		body.put("maintenanceCharge", 2500);
		body.put("reason", "Annual revision");
		mvc.perform(post(base + "/amendments")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.kind").value("RENT_REVISION"))
				.andExpect(jsonPath("$.rentAmount").value(30000.0));

		mvc.perform(get(base + "/terms").param("on", THIS_MONTH.atDay(1).toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rentAmount").value(30000.0))
				.andExpect(jsonPath("$.maintenanceCharge").value(2500.0));

		mvc.perform(get(base + "/terms").param("on", LAST_MONTH.atDay(15).toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rentAmount").value(25000.0));

		JsonNode invoice = rentRun(f, THIS_MONTH).get("invoices").get(0);
		assertThat(new BigDecimal(invoice.get("total").asText())).isEqualByComparingTo("32500");
	}

	@Test
	void moneyChangesMustStartOnTheFirstOfAMonth() throws Exception {
		Fixture f = activeLease("L-202", "midmonth.tenant@example.com");
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/amendments")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"effectiveOn", THIS_MONTH.atDay(10).toString(),
								"rentAmount", 28000,
								"reason", "Mid-month revision"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MONEY_CHANGE_MID_MONTH"));
	}

	@Test
	void acceptedRenewalCreatesASuccessorAndCarriesTheDeposit() throws Exception {
		Fixture f = activeLease("L-203", "renew.tenant@example.com");
		String base = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId();

		mvc.perform(post(base + "/deposit")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"amountHeld", 50000,
								"receivedOn", LocalDate.now().toString()))))
				.andExpect(status().isCreated());

		LocalDate startOn = LAST_MONTH.atDay(1).plusMonths(11);
		Map<String, Object> offer = new HashMap<>();
		offer.put("startOn", startOn.toString());
		offer.put("endOn", startOn.plusMonths(11).minusDays(1).toString());
		offer.put("rentAmount", 27000);
		offer.put("respondBy", LocalDate.now().plusDays(7).toString());
		JsonNode offered = body(mvc.perform(post(base + "/renewals")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(offer)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("OFFERED"))
				.andReturn());
		String offerId = offered.get("id").asText();

		JsonNode accepted = body(mvc.perform(post(base + "/renewals/" + offerId + "/respond")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("accept", true))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACCEPTED"))
				.andReturn());
		String successorId = accepted.get("successorLeaseId").asText();
		assertThat(successorId).isNotBlank();

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/leases/" + successorId)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lease.status").value("PENDING_SIGNATURE"))
				.andExpect(jsonPath("$.lease.previousLeaseId").value(f.leaseId().toString()))
				.andExpect(jsonPath("$.lease.rentAmount").value(27000.0))
				.andExpect(jsonPath("$.parties.length()").value(1));

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + successorId + "/activate")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE"));

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/leases/" + successorId + "/deposit")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.amountHeld").value(50000.0))
				.andExpect(jsonPath("$.status").value("HELD"));
	}

	@Test
	void moveOutAndDepositDispositionSettleTheBalance() throws Exception {
		Fixture f = activeLease("L-204", "deposit.tenant@example.com");
		String base = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId();

		mvc.perform(post(base + "/deposit")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"amountHeld", 50000,
								"receivedOn", LocalDate.now().toString()))))
				.andExpect(status().isCreated());

		mvc.perform(post(base + "/move-out")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"movedOutOn", LocalDate.now().toString(),
								"notes", "Keys returned"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ENDED"))
				.andExpect(jsonPath("$.movedOutOn").value(LocalDate.now().toString()));

		mvc.perform(post(base + "/deposit/disposition")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("deductions", java.util.List.of(
								Map.of("category", "DAMAGE", "amount", 5000, "description", "Broken door"),
								Map.of("category", "CLEANING", "amount", 2000))))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.deposit.status").value("DISPOSED"))
				.andExpect(jsonPath("$.deposit.deductionsTotal").value(7000.0))
				.andExpect(jsonPath("$.deposit.refundAmount").value(43000.0))
				.andExpect(jsonPath("$.deductions.length()").value(2))
				.andExpect(jsonPath("$.chargeInvoiceId").isNotEmpty())
				.andExpect(jsonPath("$.adjustmentReceiptId").isNotEmpty());

		mvc.perform(post(base + "/deposit/refund")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reference", "NEFT-REFUND-1"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REFUNDED"))
				.andExpect(jsonPath("$.refundAmount").value(43000.0))
				.andExpect(jsonPath("$.refundReference").value("NEFT-REFUND-1"));
	}

	@Test
	void deductionsCannotExceedTheDeposit() throws Exception {
		Fixture f = activeLease("L-205", "overdeposit.tenant@example.com");
		String base = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId();
		mvc.perform(post(base + "/deposit")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"amountHeld", 10000,
								"receivedOn", LocalDate.now().toString()))))
				.andExpect(status().isCreated());
		mvc.perform(post(base + "/move-out")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("movedOutOn", LocalDate.now().toString()))))
				.andExpect(status().isOk());

		mvc.perform(post(base + "/deposit/disposition")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("deductions", java.util.List.of(
								Map.of("category", "DAMAGE", "amount", 15000, "description", "Major damage"))))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("DEDUCTIONS_EXCEED_DEPOSIT"));
	}
}
