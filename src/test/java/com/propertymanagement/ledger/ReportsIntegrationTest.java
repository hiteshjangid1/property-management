package com.propertymanagement.ledger;

import com.propertymanagement.billing.BillingTestSupport;
import com.propertymanagement.billing.domain.BillingRules;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReportsIntegrationTest extends BillingTestSupport {

	@Test
	void rentRollShowsTheOccupiedUnitAndOpenBalance() throws Exception {
		Fixture f = activeLease("R-101", "rentroll.tenant@example.com");
		rentRun(f, LAST_MONTH);

		JsonNode report = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/reports/rent-roll")
						.param("asOf", LAST_MONTH.atEndOfMonth().toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());

		assertThat(report.get("rows").size()).isEqualTo(1);
		JsonNode row = report.get("rows").get(0);
		assertThat(row.get("unitLabel").asText()).isEqualTo("R-101");
		assertThat(row.get("tenantName").asText()).isEqualTo("Test Tenant");
		assertThat(row.get("monthlyRent").decimalValue()).isEqualByComparingTo("25000");
		assertThat(row.get("monthlyMaintenance").decimalValue()).isEqualByComparingTo("2000");
		assertThat(row.get("invoiceBalance").decimalValue()).isEqualByComparingTo("27000");
		assertThat(report.get("totalInvoiceBalance").decimalValue()).isEqualByComparingTo("27000");
	}

	@Test
	void agingBucketsOutstandingInvoices() throws Exception {
		Fixture f = activeLease("R-102", "aging.tenant@example.com");
		rentRun(f, LAST_MONTH);

		JsonNode report = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/reports/aging")
						.param("asOf", LAST_MONTH.atEndOfMonth().toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());

		assertThat(report.get("rows").size()).isEqualTo(1);
		assertThat(report.get("totalOutstanding").decimalValue()).isEqualByComparingTo("27000");
		assertThat(report.get("buckets").get("0-30").decimalValue()).isEqualByComparingTo("27000");
		assertThat(report.get("rows").get(0).get("bucket").asText()).isEqualTo("0-30");
	}

	@Test
	void depositRegisterShowsHeldDeposits() throws Exception {
		Fixture f = activeLease("R-103", "deposit.register@example.com");
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/deposit")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("amountHeld", 50000,
								"receivedOn", LocalDate.now().toString(), "reference", "DD-1"))))
				.andExpect(status().isCreated());

		JsonNode report = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/reports/deposit-register")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());

		assertThat(report.get("rows").size()).isEqualTo(1);
		assertThat(report.get("totalHeld").decimalValue()).isEqualByComparingTo("50000");
		assertThat(report.get("rows").get(0).get("status").asText()).isEqualTo("HELD");
	}

	@Test
	void cashBookTracksReceipts() throws Exception {
		Fixture f = activeLease("R-104", "cashbook.tenant@example.com");
		rentRun(f, LAST_MONTH);
		recordReceipt(f, "UPI", "10000", "UPI-CASH-1", null);

		JsonNode report = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/reports/cash-book")
						.param("from", LAST_MONTH.atDay(1).toString())
						.param("to", LocalDate.now().toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());

		assertThat(report.get("rows").size()).isEqualTo(1);
		assertThat(report.get("totalIn").decimalValue()).isEqualByComparingTo("10000");
		assertThat(report.get("totalOut").decimalValue()).isEqualByComparingTo("0");
		assertThat(report.get("closingBalance").decimalValue()).isEqualByComparingTo("10000");
	}

	@Test
	void fySummaryAndTdsRegisterReflectThePeriod() throws Exception {
		Fixture f = activeLease("R-105", "fysummary.tenant@example.com");
		rentRun(f, LAST_MONTH);
		recordReceipt(f, "TDS_CERTIFICATE", "5000", "TDS-FY-1", null);
		String fy = BillingRules.financialYear(LAST_MONTH.atDay(1), 4);

		JsonNode summary = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/reports/fy-summary")
						.param("fy", fy)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(summary.get("financialYear").asText()).isEqualTo(fy);
		assertThat(summary.get("totalIncome").decimalValue()).isEqualByComparingTo("27000");
		assertThat(summary.get("receiptsByMethod").get("TDS_CERTIFICATE").decimalValue())
				.isEqualByComparingTo("5000");
		assertThat(summary.get("tdsReceivable").decimalValue()).isEqualByComparingTo("5000");
		assertThat(summary.get("tenantReceivable").decimalValue()).isEqualByComparingTo("22000");

		JsonNode tds = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/reports/tds-register")
						.param("fy", fy)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(tds.get("rows").size()).isEqualTo(1);
		assertThat(tds.get("total").decimalValue()).isEqualByComparingTo("5000");
		assertThat(tds.get("rows").get(0).get("reference").asText()).isEqualTo("TDS-FY-1");
	}
}
