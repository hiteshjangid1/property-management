package com.propertymanagement.billing;

import com.propertymanagement.billing.domain.BillingRules;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantBillingIntegrationTest extends BillingTestSupport {

	@Test
	void tenantSeesDuesAndPaysThroughTheGateway() throws Exception {
		Fixture f = activeLease("T-101", "pay.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();
		String tenant = tenantToken(f);
		String base = "/api/v1/portal/leases/" + f.leaseId();

		mvc.perform(get(base + "/dues").header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalDue").value(27000.0))
				.andExpect(jsonPath("$.openInvoices.length()").value(1));

		mvc.perform(get(base + "/invoices/" + invoiceId).header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lines.length()").value(2));

		JsonNode paid = body(mvc.perform(post(base + "/payments")
						.header("Authorization", bearer(tenant))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 27000, "invoiceId", invoiceId,
								"idempotencyKey", "checkout-1"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.receipt.method").value("GATEWAY"))
				.andExpect(jsonPath("$.receipt.gatewayReference").isNotEmpty())
				.andReturn());
		assertThat(paid.get("allocations").size()).isEqualTo(1);

		mvc.perform(post(base + "/payments")
						.header("Authorization", bearer(tenant))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 27000, "idempotencyKey", "checkout-1"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.receipt.id").value(paid.get("receipt").get("id").asText()));

		mvc.perform(get(base + "/dues").header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalDue").value(0));

		mvc.perform(get(base + "/receipts").header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void aFailedGatewayPaymentRecordsNothing() throws Exception {
		Fixture f = activeLease("T-102", "fail.tenant@example.com");
		rentRun(f, LAST_MONTH);
		String tenant = tenantToken(f);
		String base = "/api/v1/portal/leases/" + f.leaseId();

		mvc.perform(post(base + "/payments")
						.header("Authorization", bearer(tenant))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 27000, "simulateFailure", true))))
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.code").value("PAYMENT_FAILED"));

		mvc.perform(get(base + "/receipts").header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get(base + "/dues").header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalDue").value(27000.0));
	}

	@Test
	void staffReversalRefundsAGatewayPayment() throws Exception {
		Fixture f = activeLease("T-103", "refund.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();
		String tenant = tenantToken(f);

		String receiptId = body(mvc.perform(post("/api/v1/portal/leases/" + f.leaseId() + "/payments")
						.header("Authorization", bearer(tenant))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 27000))))
				.andExpect(status().isCreated())
				.andReturn()).get("receipt").get("id").asText();

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/reverse")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "Duplicate payment"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.receipt.status").value("REVERSED"));

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/invoices/" + invoiceId)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.invoice.status").value("OPEN"));
	}

	@Test
	void rentSummaryCoversTheFinancialYear() throws Exception {
		Fixture f = activeLease("T-104", "summary.tenant@example.com");
		rentRun(f, LAST_MONTH);
		recordReceipt(f, "UPI", "27000", "UPI-S1", null);
		String tenant = tenantToken(f);
		int fy = Integer.parseInt(BillingRules.financialYear(LocalDate.now(), 4).substring(0, 4));

		mvc.perform(get("/api/v1/portal/leases/" + f.leaseId() + "/rent-summary")
						.param("fy", String.valueOf(fy))
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.financialYear").value(BillingRules.financialYear(LocalDate.now(), 4)))
				.andExpect(jsonPath("$.totalPaid").value(27000.0))
				.andExpect(jsonPath("$.receipts.length()").value(1));
	}

	@Test
	void tenantCannotSeeAnotherLeasesMoney() throws Exception {
		Fixture mine = activeLease("T-105", "mine.tenant@example.com");
		Fixture theirs = activeLease("T-106", "theirs.tenant@example.com");
		String tenant = tenantToken(mine);

		mvc.perform(get("/api/v1/portal/leases/" + theirs.leaseId() + "/dues")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/portal/leases/" + theirs.leaseId() + "/payments")
						.header("Authorization", bearer(tenant))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 100))))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/properties/" + mine.propertyId() + "/invoices")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isForbidden());
	}
}
