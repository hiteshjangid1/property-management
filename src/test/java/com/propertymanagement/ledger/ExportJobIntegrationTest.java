package com.propertymanagement.ledger;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ExportJobIntegrationTest extends BillingTestSupport {

	@Test
	void rentRollExportsToCsvAndTrialBalanceToXlsx() throws Exception {
		Fixture f = activeLease("E-101", "export.tenant@example.com");
		rentRun(f, LAST_MONTH);

		JsonNode csvJob = body(mvc.perform(post("/api/v1/exports")
						.param("propertyId", f.propertyId().toString())
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("type", "RENT_ROLL", "format", "CSV"))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(csvJob.get("status").asText()).isEqualTo("COMPLETED");
		assertThat(csvJob.get("rowCount").asInt()).isEqualTo(1);
		assertThat(csvJob.get("fileName").asText()).endsWith(".csv");

		MvcResult csv = mvc.perform(get("/api/v1/exports/" + csvJob.get("id").asText() + "/download")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(csv.getResponse().getContentType()).contains("text/csv");
		String content = csv.getResponse().getContentAsString();
		assertThat(content).contains("Unit,Tenant,Status");
		assertThat(content).contains("E-101");

		JsonNode xlsxJob = body(mvc.perform(post("/api/v1/exports")
						.param("propertyId", f.propertyId().toString())
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("type", "TRIAL_BALANCE", "format", "XLSX"))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(xlsxJob.get("status").asText()).isEqualTo("COMPLETED");
		assertThat(xlsxJob.get("fileName").asText()).endsWith(".xlsx");

		MvcResult xlsx = mvc.perform(get("/api/v1/exports/" + xlsxJob.get("id").asText() + "/download")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(xlsx.getResponse().getContentType()).contains("spreadsheetml");
		byte[] bytes = xlsx.getResponse().getContentAsByteArray();
		assertThat(bytes.length).isGreaterThan(4);
		assertThat(new String(bytes, 0, 2)).isEqualTo("PK");

		JsonNode jobs = body(mvc.perform(get("/api/v1/exports")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(jobs.get("items").size()).isGreaterThanOrEqualTo(2);
	}
}
