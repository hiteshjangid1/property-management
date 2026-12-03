package com.propertymanagement.ledger;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ManagementFeeIntegrationTest extends BillingTestSupport {

	@Test
	void issuesFeeWithGstAndSettlesWithTds() throws Exception {
		Fixture f = activeLease("M-101", "mgmtfee.tenant@example.com");
		Map<String, Object> agreement = new HashMap<>();
		agreement.put("feeType", "FLAT_MONTHLY");
		agreement.put("rate", 5000);
		agreement.put("minimumFee", 0);
		agreement.put("gstRate", 18);
		agreement.put("approvalThreshold", 10000);
		agreement.put("effectiveFrom", LAST_MONTH.atDay(1).toString());
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/fee-agreements")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(agreement)))
				.andExpect(status().isCreated());

		JsonNode issued = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/management-fees")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("period", LAST_MONTH.toString()))))
				.andExpect(status().isCreated())
				.andReturn());
		String invoiceId = issued.get("id").asText();
		assertThat(issued.get("invoiceNo").asText()).startsWith("MF/");
		assertThat(issued.get("baseFee").decimalValue()).isEqualByComparingTo("5000");
		assertThat(issued.get("gstRate").decimalValue()).isEqualByComparingTo("18");
		assertThat(issued.get("gstAmount").decimalValue()).isEqualByComparingTo("900");
		assertThat(issued.get("total").decimalValue()).isEqualByComparingTo("5900");
		assertThat(issued.get("status").asText()).isEqualTo("ISSUED");

		JsonNode afterIssue = trialBalance(f);
		assertThat(afterIssue.get("balanced").asBoolean()).isTrue();
		assertThat(amount(afterIssue, "1300")).isEqualByComparingTo("5900");
		assertThat(amount(afterIssue, "4100")).isEqualByComparingTo("5000");
		assertThat(amount(afterIssue, "2200")).isEqualByComparingTo("900");

		JsonNode paid = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/management-fees/" + invoiceId + "/pay")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("paidOn", LocalDate.now().toString(),
								"tdsAmount", 590, "reference", "NEFT-MF-1"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(paid.get("status").asText()).isEqualTo("PAID");
		assertThat(paid.get("tdsAmount").decimalValue()).isEqualByComparingTo("590");
		assertThat(paid.get("paidAmount").decimalValue()).isEqualByComparingTo("5900");
		assertThat(paid.get("balance").decimalValue()).isEqualByComparingTo("0");

		JsonNode afterPayment = trialBalance(f);
		assertThat(afterPayment.get("balanced").asBoolean()).isTrue();
		assertThat(amount(afterPayment, "1300")).isEqualByComparingTo("0");
		assertThat(amount(afterPayment, "1010")).isEqualByComparingTo("5310");
		assertThat(amount(afterPayment, "1200")).isEqualByComparingTo("590");
		assertThat(amount(afterPayment, "2200")).isEqualByComparingTo("900");

		JsonNode list = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/management-fees")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(list.size()).isEqualTo(1);
		assertThat(list.get(0).get("invoiceNo").asText()).isEqualTo(issued.get("invoiceNo").asText());
	}

	@Test
	void rejectsASecondInvoiceForTheSamePropertyAndPeriod() throws Exception {
		Fixture f = activeLease("M-102", "mgmtfee.duplicate@example.com");
		Map<String, Object> agreement = new HashMap<>();
		agreement.put("feeType", "FLAT_MONTHLY");
		agreement.put("rate", 5000);
		agreement.put("minimumFee", 0);
		agreement.put("gstRate", 18);
		agreement.put("approvalThreshold", 10000);
		agreement.put("effectiveFrom", LAST_MONTH.atDay(1).toString());
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/fee-agreements")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(agreement)))
				.andExpect(status().isCreated());

		Map<String, Object> issue = Map.of("period", LAST_MONTH.toString());
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/management-fees")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(issue)))
				.andExpect(status().isCreated());
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/management-fees")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(issue)))
				.andExpect(status().isConflict())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
						.value("MANAGEMENT_FEE_EXISTS"));
	}

	private JsonNode trialBalance(Fixture f) throws Exception {
		return body(mvc.perform(get("/api/v1/ledger/trial-balance")
						.param("propertyId", f.propertyId().toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
	}

	private BigDecimal amount(JsonNode trialBalance, String accountCode) {
		for (JsonNode row : trialBalance.get("rows")) {
			if (accountCode.equals(row.get("accountCode").asText())) {
				return row.get("balance").decimalValue();
			}
		}
		throw new AssertionError("Account " + accountCode + " not found in trial balance");
	}
}
