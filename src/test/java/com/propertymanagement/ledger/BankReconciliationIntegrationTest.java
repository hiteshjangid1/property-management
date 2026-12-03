package com.propertymanagement.ledger;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BankReconciliationIntegrationTest extends BillingTestSupport {

	@Test
	void importedStatementLineAutoMatchesTheReceiptAndReconciles() throws Exception {
		Fixture f = activeLease("B-101", "bank.tenant@example.com");
		rentRun(f, LAST_MONTH);
		recordReceipt(f, "UPI", "27000", "UPI-BANK-1", null);

		Map<String, Object> transaction = new HashMap<>();
		transaction.put("valueDate", LocalDate.now().toString());
		transaction.put("description", "UPI settlement");
		transaction.put("amount", 27000);
		transaction.put("reference", "UPI-BANK-1");

		JsonNode imported = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/bank-transactions/import")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("transactions", List.of(transaction)))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(imported.size()).isEqualTo(1);
		assertThat(imported.get(0).get("status").asText()).isEqualTo("UNMATCHED");

		JsonNode auto = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/bank-transactions/auto-match")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(auto.get("matched").asInt()).isEqualTo(1);
		assertThat(auto.get("remaining").asInt()).isEqualTo(0);

		JsonNode matched = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/bank-transactions")
						.param("status", "MATCHED")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(matched.size()).isEqualTo(1);
		assertThat(matched.get(0).get("matchedLineId").isNull()).isFalse();

		JsonNode summary = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/reconciliation/bank")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(summary.get("matchedCount").asInt()).isEqualTo(1);
		assertThat(summary.get("unmatchedCount").asInt()).isEqualTo(0);
		assertThat(summary.get("statementBalance").decimalValue()).isEqualByComparingTo("27000");
		assertThat(summary.get("ledgerBalance").decimalValue()).isEqualByComparingTo("27000");
		assertThat(summary.get("difference").decimalValue()).isEqualByComparingTo("0");

		JsonNode deposits = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/reconciliation/deposits")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(deposits.get("liabilityBalance").decimalValue()).isEqualByComparingTo("0");
		assertThat(deposits.get("registerBalance").decimalValue()).isEqualByComparingTo("0");
		assertThat(deposits.get("depositBankBalance").decimalValue()).isEqualByComparingTo("0");
		assertThat(deposits.get("liabilityVsRegister").decimalValue()).isEqualByComparingTo("0");
	}
}
