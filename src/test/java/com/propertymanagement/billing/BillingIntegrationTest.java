package com.propertymanagement.billing;

import com.propertymanagement.billing.domain.BillingRules;
import com.propertymanagement.lease.domain.ProrationRule;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BillingIntegrationTest extends BillingTestSupport {

	@Test
	void rentRunBillsRentAndMaintenanceOnce() throws Exception {
		Fixture f = activeLease("R-101", "run.tenant@example.com");

		JsonNode first = rentRun(f, LAST_MONTH);
		assertThat(first.get("created").asInt()).isEqualTo(1);
		JsonNode invoice = first.get("invoices").get(0);
		assertThat(new BigDecimal(invoice.get("total").asText())).isEqualByComparingTo("27000");
		assertThat(invoice.get("status").asText()).isEqualTo("OPEN");
		assertThat(invoice.get("dueOn").asText()).isEqualTo(LAST_MONTH.atDay(5).toString());
		assertThat(invoice.get("invoiceNo").asText()).startsWith("INV/");

		JsonNode second = rentRun(f, LAST_MONTH);
		assertThat(second.get("created").asInt()).isZero();
		assertThat(second.get("skipped").asInt()).isEqualTo(1);

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/invoices/" + invoice.get("id").asText())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lines.length()").value(2))
				.andExpect(jsonPath("$.lines[0].chargeType").value("RENT"))
				.andExpect(jsonPath("$.lines[1].chargeType").value("MAINTENANCE"));
	}

	@Test
	void rentRunProratesAMidMonthMoveIn() throws Exception {
		LocalDate start = LAST_MONTH.atDay(16);
		Fixture f = activeLease("R-102", "prorate.tenant@example.com", start);
		LocalDate end = start.plusMonths(11).minusDays(1);

		JsonNode invoice = rentRun(f, LAST_MONTH).get("invoices").get(0);
		BigDecimal rent = BillingRules.proratedRent(new BigDecimal("25000"), ProrationRule.ACTUAL_DAYS,
				LAST_MONTH, start, end);
		BigDecimal maintenance = BillingRules.proratedRent(new BigDecimal("2000"), ProrationRule.ACTUAL_DAYS,
				LAST_MONTH, start, end);
		assertThat(new BigDecimal(invoice.get("total").asText())).isEqualByComparingTo(rent.add(maintenance));
		assertThat(invoice.get("dueOn").asText()).isEqualTo(start.toString());
	}

	@Test
	void draftLeasesAreNotBilled() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Draft Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "D-101"));
		createLease(admin, propertyId, unitId);

		mvc.perform(post("/api/v1/properties/" + propertyId + "/rent-runs")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("period", THIS_MONTH.toString()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.created").value(0));
	}

	@Test
	void rejectsAMalformedPeriod() throws Exception {
		Fixture f = activeLease("R-103", "period.tenant@example.com");
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/rent-runs")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("period", "2026-13"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PERIOD"));
	}

	@Test
	void partialPaymentOverpaymentAndAdvanceCredit() throws Exception {
		Fixture f = activeLease("R-104", "partial.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();

		JsonNode partial = recordReceipt(f, "UPI", "10000", "UPI-1", null);
		assertThat(partial.get("receipt").get("receiptNo").asText()).startsWith("RCT/");
		assertThat(partial.get("allocations").size()).isEqualTo(1);
		invoice(f, invoiceId)
				.andExpect(jsonPath("$.invoice.status").value("PARTIALLY_PAID"))
				.andExpect(jsonPath("$.invoice.balance").value(17000.0));

		JsonNode over = recordReceipt(f, "BANK_TRANSFER", "20000", "NEFT-1", null);
		assertThat(new BigDecimal(over.get("receipt").get("unappliedAmount").asText()))
				.isEqualByComparingTo("3000");
		invoice(f, invoiceId).andExpect(jsonPath("$.invoice.status").value("PAID"));

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/dues")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalDue").value(0))
				.andExpect(jsonPath("$.credit").value(3000.0));

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/receipts")
						.param("unapplied", "true")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1));

		JsonNode next = rentRun(f, THIS_MONTH).get("invoices").get(0);
		invoice(f, next.get("id").asText())
				.andExpect(jsonPath("$.invoice.status").value("PARTIALLY_PAID"))
				.andExpect(jsonPath("$.invoice.amountPaid").value(3000.0))
				.andExpect(jsonPath("$.invoice.balance").value(24000.0));
	}

	@Test
	void chequeUpiAndBankTransferNeedAReference() throws Exception {
		Fixture f = activeLease("R-105", "ref.tenant@example.com");
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/receipts")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(receiptBody("CHEQUE", "5000", null, null))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PAYMENT_REFERENCE_REQUIRED"));

		JsonNode cash = recordReceipt(f, "CASH", "5000", null, null);
		assertThat(cash.get("receipt").get("method").asText()).isEqualTo("CASH");
	}

	@Test
	void anIdempotencyKeyRecordsTheReceiptOnlyOnce() throws Exception {
		Fixture f = activeLease("R-106", "idem.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();

		JsonNode first = recordReceipt(f, "UPI", "5000", "UPI-9", "rcpt-key-1");
		JsonNode second = recordReceipt(f, "UPI", "5000", "UPI-9", "rcpt-key-1");
		assertThat(second.get("receipt").get("id").asText()).isEqualTo(first.get("receipt").get("id").asText());
		invoice(f, invoiceId).andExpect(jsonPath("$.invoice.amountPaid").value(5000.0));
	}

	@Test
	void explicitAllocationCannotExceedTheInvoiceBalance() throws Exception {
		Fixture f = activeLease("R-107", "alloc.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();

		Map<String, Object> body = receiptBody("UPI", "30000", "UPI-2", null);
		body.put("allocations", List.of(Map.of("invoiceId", invoiceId, "amount", 28000)));
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/receipts")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ALLOCATION_EXCEEDS_BALANCE"));

		invoice(f, invoiceId).andExpect(jsonPath("$.invoice.amountPaid").value(0));
	}

	@Test
	void aBouncedChequeReversesCleanlyAndChargesAReturnFee() throws Exception {
		Fixture f = activeLease("R-108", "bounce.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();
		String receiptId = recordReceipt(f, "CHEQUE", "27000", "CHQ-000123", null)
				.get("receipt").get("id").asText();
		invoice(f, invoiceId).andExpect(jsonPath("$.invoice.status").value("PAID"));

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/bounce")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "Insufficient funds", "bounceFee", 500))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.receipt.status").value("BOUNCED"))
				.andExpect(jsonPath("$.receipt.unappliedAmount").value(0))
				.andExpect(jsonPath("$.allocations[0].reversed").value(true));

		invoice(f, invoiceId)
				.andExpect(jsonPath("$.invoice.status").value("OPEN"))
				.andExpect(jsonPath("$.invoice.balance").value(27000.0));

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/dues")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalDue").value(27500.0))
				.andExpect(jsonPath("$.openInvoices.length()").value(2));

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/bounce")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "Again"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RECEIPT_NOT_CLEARED"));
	}

	@Test
	void onlyChequesBounce() throws Exception {
		Fixture f = activeLease("R-109", "upibounce.tenant@example.com");
		String receiptId = recordReceipt(f, "UPI", "1000", "UPI-3", null).get("receipt").get("id").asText();
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/receipts/" + receiptId + "/bounce")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "x"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("NOT_A_CHEQUE"));
	}

	@Test
	void lateFeeIsAppliedOnceAfterGraceAndCanBeWaivedWithReason() throws Exception {
		Fixture f = activeLease("R-110", "late.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();
		String path = "/api/v1/properties/" + f.propertyId() + "/late-fees/apply";

		mvc.perform(post(path).param("asOf", LAST_MONTH.atDay(8).toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.applied").value(0));

		mvc.perform(post(path).param("asOf", LAST_MONTH.atDay(9).toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.applied").value(1))
				.andExpect(jsonPath("$.invoices[0].total").value(28040.0));

		mvc.perform(post(path).param("asOf", LAST_MONTH.atDay(20).toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.applied").value(0));

		JsonNode detail = body(invoice(f, invoiceId).andReturn());
		String lateLineId = null;
		for (JsonNode line : detail.get("lines")) {
			if ("LATE_FEE".equals(line.get("chargeType").asText())) {
				lateLineId = line.get("id").asText();
			}
		}
		assertThat(lateLineId).isNotNull();
		String waivePath = "/api/v1/properties/" + f.propertyId() + "/invoices/" + invoiceId
				+ "/lines/" + lateLineId + "/waive";

		mvc.perform(post(waivePath).header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 1040, "reason", " "))))
				.andExpect(status().isBadRequest());

		mvc.perform(post(waivePath).header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amount", 1040, "reason", "First delay, goodwill"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.invoice.total").value(27000.0));

		mvc.perform(get("/api/v1/audit-events").param("action", "invoice.line_waived")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void adhocChargesAndVoid() throws Exception {
		Fixture f = activeLease("R-111", "adhoc.tenant@example.com");
		String path = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/invoices";

		mvc.perform(post(path).header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("lines",
								List.of(Map.of("chargeType", "MISCELLANEOUS", "amount", 300))))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("CHARGE_REASON_REQUIRED"));

		JsonNode created = body(mvc.perform(post(path).header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("lines", List.of(
								Map.of("chargeType", "ELECTRICITY", "description", "BESCOM Nov", "amount", 1850),
								Map.of("chargeType", "WATER", "amount", 400))))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.invoice.kind").value("ADHOC"))
				.andExpect(jsonPath("$.invoice.total").value(2250.0))
				.andExpect(jsonPath("$.lines[1].description").value("Water charges"))
				.andReturn());

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/invoices/"
						+ created.get("invoice").get("id").asText() + "/void")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "Raised on wrong lease"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("VOID"))
				.andExpect(jsonPath("$.balance").value(0));
	}

	@Test
	void invoiceWithPaymentsCannotBeVoided() throws Exception {
		Fixture f = activeLease("R-112", "void.tenant@example.com");
		String invoiceId = rentRun(f, LAST_MONTH).get("invoices").get(0).get("id").asText();
		recordReceipt(f, "CASH", "1000", null, null);
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/invoices/" + invoiceId + "/void")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("reason", "x"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVOICE_HAS_PAYMENTS"));
	}

	@Test
	void delinquencyWorklistAgesOverdueBalances() throws Exception {
		Fixture f = activeLease("R-113", "aging.tenant@example.com");
		rentRun(f, LAST_MONTH);
		LocalDate asOf = LAST_MONTH.atDay(5).plusDays(45);

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/delinquency")
						.param("asOf", asOf.toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalOutstanding").value(27000.0))
				.andExpect(jsonPath("$.rows.length()").value(1))
				.andExpect(jsonPath("$.rows[0].unitLabel").value("R-113"))
				.andExpect(jsonPath("$.rows[0].primaryTenant").value("Test Tenant"))
				.andExpect(jsonPath("$.rows[0].buckets['31-60']").value(27000.0))
				.andExpect(jsonPath("$.buckets['0-30']").value(0));
	}

	@Test
	void billingIsScopedAndPermissioned() throws Exception {
		Fixture f = activeLease("R-114", "scope.tenant@example.com");
		String admin = f.admin();
		UUID other = idOf(createProperty(admin, "Other Residency"));

		var manager = createUser(admin, "billing.manager@example.com", Set.of("MANAGER"), Set.of(other));
		String managerToken = acceptInvitation(invitationToken(manager), VALID_PASSWORD);
		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/invoices")
						.header("Authorization", bearer(managerToken)))
				.andExpect(status().isNotFound());

		var technician = createUser(admin, "billing.tech@example.com", Set.of("TECHNICIAN"), Set.of(f.propertyId()));
		String techToken = acceptInvitation(invitationToken(technician), VALID_PASSWORD);
		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/invoices")
						.header("Authorization", bearer(techToken)))
				.andExpect(status().isForbidden());

		var accountant = createUser(admin, "billing.accountant@example.com", Set.of("ACCOUNTANT"),
				Set.of(f.propertyId()));
		String accountantToken = acceptInvitation(invitationToken(accountant), VALID_PASSWORD);
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/rent-runs")
						.header("Authorization", bearer(accountantToken))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("period", LAST_MONTH.toString()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.created").value(1));

		var leasing = createUser(admin, "billing.leasing@example.com", Set.of("LEASING"), Set.of(f.propertyId()));
		String leasingToken = acceptInvitation(invitationToken(leasing), VALID_PASSWORD);
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/receipts")
						.header("Authorization", bearer(leasingToken))
						.contentType("application/json")
						.content(json.writeValueAsString(receiptBody("CASH", "100", null, null))))
				.andExpect(status().isForbidden());
	}

	private org.springframework.test.web.servlet.ResultActions invoice(Fixture f, String invoiceId)
			throws Exception {
		return mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/invoices/" + invoiceId)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk());
	}
}
