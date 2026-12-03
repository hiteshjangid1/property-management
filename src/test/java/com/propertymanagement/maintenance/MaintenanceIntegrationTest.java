package com.propertymanagement.maintenance;

import com.propertymanagement.billing.BillingTestSupport;
import com.propertymanagement.maintenance.repository.WorkOrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MaintenanceIntegrationTest extends BillingTestSupport {

	@Autowired
	private WorkOrderRepository workOrderRepository;

	@Test
	void tenantRaisesAndStaffWorksTheOrderToClose() throws Exception {
		Fixture f = activeLease("M-101", "maint.tenant@example.com");
		String tenant = tenantToken(f);

		Map<String, Object> raise = new HashMap<>();
		raise.put("category", "PLUMBING");
		raise.put("title", "Leaking kitchen tap");
		raise.put("description", "Water drips continuously");
		raise.put("permissionToEnter", true);
		JsonNode created = body(mvc.perform(post("/api/v1/portal/leases/" + f.leaseId() + "/work-orders")
						.header("Authorization", bearer(tenant))
						.contentType("application/json")
						.content(json.writeValueAsString(raise)))
				.andExpect(status().isCreated())
				.andReturn()).get("workOrder");
		String workOrderId = created.get("id").asText();
		assertThat(created.get("workOrderNo").asText()).startsWith("WO/");
		assertThat(created.get("status").asText()).isEqualTo("NEW");
		assertThat(created.get("priority").asText()).isEqualTo("HIGH");
		assertThat(created.get("leaseId").asText()).isEqualTo(f.leaseId().toString());

		mvc.perform(get("/api/v1/portal/leases/" + f.leaseId() + "/work-orders")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		String base = "/api/v1/properties/" + f.propertyId() + "/work-orders/" + workOrderId;
		mvc.perform(post(base + "/triage")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("priority", "EMERGENCY", "note", "Flood risk"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workOrder.status").value("TRIAGED"))
				.andExpect(jsonPath("$.workOrder.priority").value("EMERGENCY"));

		mvc.perform(post(base + "/assign")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of("vendorName", "Fix-It Plumbing"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workOrder.status").value("ASSIGNED"))
				.andExpect(jsonPath("$.workOrder.vendorName").value("Fix-It Plumbing"));

		mvc.perform(post(base + "/schedule")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"scheduledFor", Instant.now().plusSeconds(86_400).toString()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workOrder.status").value("SCHEDULED"));

		mvc.perform(post(base + "/start")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workOrder.status").value("IN_PROGRESS"));

		Map<String, Object> cost = new HashMap<>();
		cost.put("labourCost", 500);
		cost.put("materialsCost", 250);
		cost.put("billableTo", "OWNER");
		cost.put("note", "Washer replaced");
		mvc.perform(post(base + "/complete")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(cost)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workOrder.status").value("COMPLETED"))
				.andExpect(jsonPath("$.workOrder.billableTo").value("OWNER"));

		mvc.perform(post(base + "/close")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workOrder.status").value("CLOSED"))
				.andExpect(jsonPath("$.events.length()").value(7));
	}

	@Test
	void rejectsASkippedTransition() throws Exception {
		Fixture f = activeLease("M-102", "skip.tenant@example.com");
		JsonNode created = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"category", "ELECTRICAL", "title", "Flickering light"))))
				.andExpect(status().isCreated())
				.andReturn()).get("workOrder");

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders/"
						+ created.get("id").asText() + "/close")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_WORK_ORDER_STATE"));
	}

	@Test
	void escalationRunRaisesTheLevelOncePerBreach() throws Exception {
		Fixture f = activeLease("M-103", "sla.tenant@example.com");
		JsonNode created = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders")
						.header("Authorization", bearer(f.admin()))
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"category", "NO_WATER", "title", "No water supply",
								"priority", "EMERGENCY"))))
				.andExpect(status().isCreated())
				.andReturn()).get("workOrder");
		String workOrderId = created.get("id").asText();

		var workOrder = workOrderRepository.findById(java.util.UUID.fromString(workOrderId)).orElseThrow();
		workOrder.setSlaDueAt(Instant.now().minusSeconds(3600));
		workOrderRepository.saveAndFlush(workOrder);

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders/escalations/run")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.escalated").value(1));

		mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/work-orders/" + workOrderId)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workOrder.escalationLevel").value(1))
				.andExpect(jsonPath("$.workOrder.slaBreached").value(true));
	}
}
