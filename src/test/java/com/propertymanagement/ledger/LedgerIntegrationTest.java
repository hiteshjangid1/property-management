package com.propertymanagement.ledger;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LedgerIntegrationTest extends BillingTestSupport {

	@Test
	void invoiceAndReceiptProduceBalancedLedger() throws Exception {
		Fixture f = activeLease("L-101", "ledger.tenant@example.com");
		JsonNode invoice = rentRun(f, LAST_MONTH).get("invoices").get(0);

		JsonNode afterInvoice = trialBalance(f);
		assertThat(afterInvoice.get("balanced").asBoolean()).isTrue();
		assertThat(amount(afterInvoice, "1100")).isEqualByComparingTo("27000");
		assertThat(amount(afterInvoice, "4000")).isEqualByComparingTo("25000");
		assertThat(amount(afterInvoice, "4010")).isEqualByComparingTo("2000");

		JsonNode receipt = recordReceipt(f, "UPI", "27000", "UPI-LEDGER-1", null);
		assertThat(receipt.get("receipt").get("unappliedAmount").decimalValue()).isEqualByComparingTo("0");

		JsonNode afterReceipt = trialBalance(f);
		assertThat(afterReceipt.get("balanced").asBoolean()).isTrue();
		assertThat(amount(afterReceipt, "1100")).isEqualByComparingTo("0");
		assertThat(amount(afterReceipt, "1010")).isEqualByComparingTo("27000");
		assertThat(amount(afterReceipt, "4000")).isEqualByComparingTo("25000");

		JsonNode statement = body(mvc.perform(get("/api/v1/ledger/accounts/1010/statement")
						.param("from", LAST_MONTH.atDay(1).toString())
						.param("to", LocalDate.now().toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(statement.get("closingBalance").decimalValue()).isEqualByComparingTo("27000");
		assertThat(statement.get("rows").size()).isEqualTo(1);

		JsonNode journal = body(mvc.perform(get("/api/v1/ledger/journal")
						.param("propertyId", f.propertyId().toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(journal.get("items").size()).isGreaterThanOrEqualTo(3);
		assertThat(invoice.get("invoiceNo").asText()).startsWith("INV/");
	}

	@Test
	void waiverReducesIncomeAndReceivable() throws Exception {
		Fixture f = activeLease("L-102", "waiver.tenant@example.com");
		JsonNode invoice = rentRun(f, LAST_MONTH).get("invoices").get(0);
		String invoiceId = invoice.get("id").asText();

		JsonNode detail = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/invoices/" + invoiceId)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		String rentLineId = null;
		for (JsonNode line : detail.get("lines")) {
			if ("RENT".equals(line.get("chargeType").asText())) {
				rentLineId = line.get("id").asText();
			}
		}
		assertThat(rentLineId).isNotNull();

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/invoices/" + invoiceId + "/lines/"
						+ rentLineId + "/waive")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 1000, "reason", "Goodwill"))))
				.andExpect(status().isOk());

		JsonNode ledger = trialBalance(f);
		assertThat(ledger.get("balanced").asBoolean()).isTrue();
		assertThat(amount(ledger, "1100")).isEqualByComparingTo("26000");
		assertThat(amount(ledger, "4000")).isEqualByComparingTo("24000");
		assertThat(amount(ledger, "4010")).isEqualByComparingTo("2000");
	}

	@Test
	void voidReversesTheInvoiceCompletely() throws Exception {
		Fixture f = activeLease("L-103", "void.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/invoices/" + invoiceId + "/void")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "Raised in error"))))
				.andExpect(status().isOk());

		JsonNode ledger = trialBalance(f);
		assertThat(ledger.get("balanced").asBoolean()).isTrue();
		assertThat(amount(ledger, "1100")).isEqualByComparingTo("0");
		assertThat(amount(ledger, "4000")).isEqualByComparingTo("0");
		assertThat(amount(ledger, "4010")).isEqualByComparingTo("0");
	}

	@Test
	void tdsReceiptDebitsTdsReceivableInsteadOfBank() throws Exception {
		Fixture f = activeLease("L-104", "tds.tenant@example.com");
		rentRun(f, LAST_MONTH);

		recordReceipt(f, "TDS_CERTIFICATE", "5000", "TDS-CERT-1", null);

		JsonNode ledger = trialBalance(f);
		assertThat(ledger.get("balanced").asBoolean()).isTrue();
		assertThat(amount(ledger, "1200")).isEqualByComparingTo("5000");
		assertThat(amount(ledger, "1100")).isEqualByComparingTo("22000");
		assertThat(amount(ledger, "1010")).isEqualByComparingTo("0");
	}

	@Test
	void depositIsALiabilityAndRefundReleasesIt() throws Exception {
		Fixture f = activeLease("D-1", "deposit.ledger@example.com");
		String admin = f.admin();
		java.util.UUID propertyId = f.propertyId();
		java.util.UUID leaseId = f.leaseId();

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/deposit")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amountHeld", 50000,
								"receivedOn", LocalDate.now().toString()))))
				.andExpect(status().isCreated());

		JsonNode held = trialBalance(admin, propertyId);
		assertThat(held.get("balanced").asBoolean()).isTrue();
		assertThat(amount(held, "1020")).isEqualByComparingTo("50000");
		assertThat(amount(held, "2000")).isEqualByComparingTo("50000");
		assertThat(amount(held, "4000")).isEqualByComparingTo("0");

		mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/deposit/refund")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reference", "NEFT-REFUND-1"))))
				.andExpect(status().isOk());

		JsonNode refunded = trialBalance(admin, propertyId);
		assertThat(refunded.get("balanced").asBoolean()).isTrue();
		assertThat(amount(refunded, "1020")).isEqualByComparingTo("0");
		assertThat(amount(refunded, "2000")).isEqualByComparingTo("0");
	}

	@Test
	void manualJournalMustBalanceAndPostsWhenItDoes() throws Exception {
		String admin = loginAdmin();
		Map<String, Object> unbalanced = new HashMap<>();
		unbalanced.put("entryDate", LocalDate.now().toString());
		unbalanced.put("memo", "Test");
		unbalanced.put("lines", List.of(
				Map.of("accountCode", "1000", "debit", 100),
				Map.of("accountCode", "4000", "credit", 90)));

		mvc.perform(post("/api/v1/ledger/journal")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(unbalanced)))
				.andExpect(status().isConflict());

		Map<String, Object> balanced = new HashMap<>();
		balanced.put("entryDate", LocalDate.now().toString());
		balanced.put("memo", "Opening cash");
		balanced.put("lines", List.of(
				Map.of("accountCode", "1000", "debit", 100),
				Map.of("accountCode", "3000", "credit", 100)));

		MvcResult result = mvc.perform(post("/api/v1/ledger/journal")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(balanced)))
				.andExpect(status().isCreated())
				.andReturn();
		JsonNode entry = body(result);
		assertThat(entry.get("entryNo").asText()).startsWith("JE/");
		assertThat(entry.get("lines").size()).isEqualTo(2);
	}

	@Test
	void closingAPeriodBlocksFurtherPostingUntilReopened() throws Exception {
		Fixture f = activeLease("L-105", "period.tenant@example.com");
		JsonNode period = body(mvc.perform(post("/api/v1/ledger/periods")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"label", "TODAY-" + java.util.UUID.randomUUID(),
								"startOn", LocalDate.now().toString(),
								"endOn", LocalDate.now().toString()))))
				.andExpect(status().isCreated())
				.andReturn());
		String periodId = period.get("id").asText();
		mvc.perform(post("/api/v1/ledger/periods/" + periodId + "/close")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk());

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/rent-runs")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("period", THIS_MONTH.toString()))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PERIOD_CLOSED"));

		mvc.perform(post("/api/v1/ledger/periods/" + periodId + "/reopen")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk());

		rentRun(f, THIS_MONTH);
	}

	@Test
	void bouncedChequeRestoresTheReceivableAndClearsTheBank() throws Exception {
		Fixture f = activeLease("L-106", "bounce.ledger@example.com");
		rentRun(f, LAST_MONTH);
		String receiptId = recordReceipt(f, "CHEQUE", "27000", "CHQ-LEDGER-1", null)
				.get("receipt").get("id").asText();

		JsonNode cleared = trialBalance(f);
		assertThat(amount(cleared, "1010")).isEqualByComparingTo("27000");
		assertThat(amount(cleared, "1100")).isEqualByComparingTo("0");

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/bounce")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "Insufficient funds"))))
				.andExpect(status().isOk());

		JsonNode bounced = trialBalance(f);
		assertThat(bounced.get("balanced").asBoolean()).isTrue();
		assertThat(amount(bounced, "1010")).isEqualByComparingTo("0");
		assertThat(amount(bounced, "1100")).isEqualByComparingTo("27000");
		assertThat(amount(bounced, "2400")).isEqualByComparingTo("0");
		assertThat(amount(bounced, "4000")).isEqualByComparingTo("25000");
		assertThat(amount(bounced, "4010")).isEqualByComparingTo("2000");
	}

	@Test
	void depositDispositionReleasesTheLiabilityAndKeepsDeductions() throws Exception {
		Fixture f = activeLease("L-107", "disposition.ledger@example.com");
		String base = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId();

		mvc.perform(post(base + "/deposit")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amountHeld", 50000,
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
						.content(json.writeValueAsString(Map.of("deductions", List.of(
								Map.of("category", "DAMAGE", "amount", 5000, "description", "Broken door"),
								Map.of("category", "CLEANING", "amount", 2000))))))
				.andExpect(status().isOk());

		JsonNode disposed = trialBalance(f);
		assertThat(disposed.get("balanced").asBoolean()).isTrue();
		assertThat(amount(disposed, "1020")).isEqualByComparingTo("50000");
		assertThat(amount(disposed, "2000")).isEqualByComparingTo("43000");
		assertThat(amount(disposed, "1100")).isEqualByComparingTo("0");
		assertThat(amount(disposed, "4030")).isEqualByComparingTo("7000");

		mvc.perform(post(base + "/deposit/refund")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reference", "NEFT-REFUND-LEDGER"))))
				.andExpect(status().isOk());

		JsonNode refunded = trialBalance(f);
		assertThat(refunded.get("balanced").asBoolean()).isTrue();
		assertThat(amount(refunded, "1020")).isEqualByComparingTo("7000");
		assertThat(amount(refunded, "2000")).isEqualByComparingTo("0");
	}

	// ---- Helpers -------------------------------------------------------

	private JsonNode trialBalance(Fixture f) throws Exception {
		return trialBalance(f.admin(), f.propertyId());
	}

	private JsonNode trialBalance(String admin, java.util.UUID propertyId) throws Exception {
		return body(mvc.perform(get("/api/v1/ledger/trial-balance")
						.param("propertyId", propertyId.toString())
						.header("Authorization", bearer(admin)))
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
