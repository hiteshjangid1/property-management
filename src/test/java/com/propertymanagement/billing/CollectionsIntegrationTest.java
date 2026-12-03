package com.propertymanagement.billing;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CollectionsIntegrationTest extends BillingTestSupport {

	@Test
	void unappliedReceiptGetsRankedSuggestionsAndCanBeApplied() throws Exception {
		Fixture f = activeLease("C-101", "suggest.tenant@example.com");
		JsonNode invoice = rentRun(f, LAST_MONTH).get("invoices").get(0);
		String invoiceId = invoice.get("id").asText();
		String invoiceNo = invoice.get("invoiceNo").asText();

		Map<String, Object> receipt = new HashMap<>();
		receipt.put("method", "UPI");
		receipt.put("amount", 10000);
		receipt.put("receivedOn", java.time.LocalDate.now().toString());
		receipt.put("reference", invoiceNo);
		receipt.put("allocations", List.of(Map.of("invoiceId", invoiceId, "amount", 5000)));
		JsonNode recorded = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/"
						+ f.leaseId() + "/receipts")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(receipt)))
				.andExpect(status().isCreated())
				.andReturn());
		String receiptId = recorded.get("receipt").get("id").asText();
		assertThat(new java.math.BigDecimal(recorded.get("receipt").get("unappliedAmount").asText()))
				.isEqualByComparingTo("5000");

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/suggestions")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].invoice.id").value(invoiceId))
				.andExpect(jsonPath("$[0].score").value(100))
				.andExpect(jsonPath("$[0].suggestedAmount").value(5000.0));

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/apply")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.receipt.unappliedAmount").value(0));

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/suggestions")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void reminderRunSendsDueAndOverdueMessagesOnce() throws Exception {
		Fixture f = activeLease("C-102", "remind.tenant@example.com");
		rentRun(f, LAST_MONTH);
		rentRun(f, THIS_MONTH);
		String asOf = THIS_MONTH.atDay(2).toString();

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/reminders/rent").param("asOf", asOf)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dueReminders").value(1))
				.andExpect(jsonPath("$.overdueReminders").value(1))
				.andExpect(jsonPath("$.messages").value(4));

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/reminders/rent").param("asOf", asOf)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dueReminders").value(0))
				.andExpect(jsonPath("$.overdueReminders").value(0))
				.andExpect(jsonPath("$.messages").value(0));
	}

	@Test
	void receiptRendersAsPdf() throws Exception {
		Fixture f = activeLease("C-103", "pdf.tenant@example.com");
		rentRun(f, LAST_MONTH);
		JsonNode receipt = recordReceipt(f, "UPI", "27000", "UPI-PDF-1", null);
		String receiptId = receipt.get("receipt").get("id").asText();

		MvcResult result = mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId
						+ "/pdf")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(result.getResponse().getContentType()).contains("application/pdf");
		assertThat(new String(result.getResponse().getContentAsByteArray(), 0, 5)).isEqualTo("%PDF-");
	}
}
