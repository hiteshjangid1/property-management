package com.propertymanagement.grievance;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GrievanceIntegrationTest extends BillingTestSupport {

	@Test
	void tenantRaisesPrivacyGrievanceAndStaffResolvesIt() throws Exception {
		Fixture f = activeLease("P7-101", "p7.tenant101@example.com");
		String tenant = tenantToken(f);

		JsonNode raised = body(mvc.perform(post("/api/v1/grievances")
						.header("Authorization", bearer(tenant))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"category", "PRIVACY",
								"subject", "Delete my old phone number",
								"description", "Please erase the phone number on my KYC record"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andReturn());
		assertThat(raised.get("reference").asText()).startsWith("GRV");
		assertThat(raised.get("propertyId").asText()).isEqualTo(f.propertyId().toString());
		assertThat(LocalDate.parse(raised.get("dueOn").asText()))
				.isEqualTo(LocalDate.now().plusDays(30));
		String grievanceId = raised.get("id").asText();

		JsonNode mine = body(mvc.perform(get("/api/v1/grievances")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(mine.get("items").size()).isEqualTo(1);

		JsonNode listed = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/grievances")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(listed.get("items").size()).isEqualTo(1);

		JsonNode inProgress = body(mvc.perform(put("/api/v1/properties/" + f.propertyId()
						+ "/grievances/" + grievanceId)
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"status", "IN_PROGRESS",
								"resolutionNote", "Checking the KYC record"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(inProgress.get("status").asText()).isEqualTo("IN_PROGRESS");

		JsonNode resolved = body(mvc.perform(put("/api/v1/properties/" + f.propertyId()
						+ "/grievances/" + grievanceId)
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"status", "RESOLVED",
								"resolutionNote", "Phone number erased"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(resolved.get("status").asText()).isEqualTo("RESOLVED");
		assertThat(resolved.get("resolvedAt").isNull()).isFalse();

		JsonNode tenantView = body(mvc.perform(get("/api/v1/grievances/" + grievanceId)
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(tenantView.get("status").asText()).isEqualTo("RESOLVED");
		assertThat(tenantView.get("resolutionNote").asText()).isEqualTo("Phone number erased");
	}

	@Test
	void invalidTransitionIsRejectedAndOverdueReportUsesTheSlaClock() throws Exception {
		Fixture f = activeLease("P7-102", "p7.tenant102@example.com");
		String tenant = tenantToken(f);

		Map<String, Object> body = new HashMap<>();
		body.put("propertyId", f.propertyId().toString());
		body.put("category", "MAINTENANCE");
		body.put("subject", "Lift noise");
		body.put("description", "The lift makes a loud noise at night");
		MvcResult created = mvc.perform(post("/api/v1/grievances")
						.header("Authorization", bearer(tenant))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
		String grievanceId = body(created).get("id").asText();

		mvc.perform(put("/api/v1/properties/" + f.propertyId() + "/grievances/" + grievanceId)
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"status", "RESOLVED",
								"resolutionNote", "Fixed"))))
				.andExpect(status().isOk());

		mvc.perform(put("/api/v1/properties/" + f.propertyId() + "/grievances/" + grievanceId)
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("status", "OPEN"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_GRIEVANCE_STATE"));

		JsonNode overdue = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/grievances/overdue")
						.param("asOf", LocalDate.now().plusDays(40).toString())
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(overdue.size()).isZero();
	}
}
