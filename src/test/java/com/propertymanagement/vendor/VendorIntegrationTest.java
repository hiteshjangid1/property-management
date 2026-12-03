package com.propertymanagement.vendor;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VendorIntegrationTest extends BillingTestSupport {

	@Test
	void vendorLifecycleKycAndPortalLogin() throws Exception {
		Fixture f = activeLease("P6-101", "p6.tenant101@example.com");
		String admin = f.admin();
		UUID vendorId = createVendor(admin, f.propertyId(), "Aqua Fix", "aqua.fix@example.com");

		JsonNode kyc = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/vendors/"
						+ vendorId + "/kyc")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("kycStatus", "VERIFIED"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(kyc.get("kycStatus").asText()).isEqualTo("VERIFIED");

		MvcResult invite = mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/vendors/"
						+ vendorId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		String vendorToken = acceptInvitation(invitationToken(invite), VALID_PASSWORD);

		JsonNode portfolio = body(mvc.perform(get("/api/v1/portal/vendor/portfolio")
						.header("Authorization", bearer(vendorToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(portfolio.get("vendor").get("id").asText()).isEqualTo(vendorId.toString());
		assertThat(portfolio.get("openWorkOrders").asInt()).isZero();

		JsonNode workOrders = body(mvc.perform(get("/api/v1/portal/vendor/work-orders")
						.header("Authorization", bearer(vendorToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(workOrders.size()).isZero();
	}

	@Test
	void vendorQuoteIsSubmittedAcceptedAndAssignsTheWorkOrder() throws Exception {
		Fixture f = activeLease("P6-102", "p6.tenant102@example.com");
		String admin = f.admin();
		UUID vendorId = createVendor(admin, f.propertyId(), "Volt Works", "volt.works@example.com");
		String vendorToken = vendorToken(admin, f.propertyId(), vendorId);

		UUID workOrderId = createWorkOrder(admin, f.propertyId(), f.unitId(), "Fan not working");
		triage(admin, f.propertyId(), workOrderId);

		JsonNode requested = body(mvc.perform(post(quotesPath(f.propertyId(), workOrderId))
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("vendorId", vendorId, "scope", "Replace fan"))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(requested.get("status").asText()).isEqualTo("REQUESTED");

		JsonNode submitted = body(mvc.perform(post("/api/v1/portal/vendor/work-orders/"
						+ workOrderId + "/quote")
						.header("Authorization", bearer(vendorToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"amount", 4500,
								"scope", "Replace fan and regulator",
								"note", "Two-hour visit"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(submitted.get("status").asText()).isEqualTo("SUBMITTED");
		assertThat(submitted.get("amount").decimalValue()).isEqualByComparingTo("4500");

		JsonNode quotes = body(mvc.perform(get(quotesPath(f.propertyId(), workOrderId))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(quotes.size()).isEqualTo(1);

		JsonNode accepted = body(mvc.perform(post(quotesPath(f.propertyId(), workOrderId) + "/"
						+ submitted.get("id").asText() + "/accept")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("note", "Go ahead"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(accepted.get("status").asText()).isEqualTo("ACCEPTED");

		JsonNode workOrder = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/work-orders/" + workOrderId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn()).get("workOrder");
		assertThat(workOrder.get("status").asText()).isEqualTo("ASSIGNED");
		assertThat(workOrder.get("vendorId").asText()).isEqualTo(vendorId.toString());

		JsonNode portalWorkOrders = body(mvc.perform(get("/api/v1/portal/vendor/work-orders")
						.header("Authorization", bearer(vendorToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(portalWorkOrders.size()).isEqualTo(1);
		assertThat(portalWorkOrders.get(0).get("id").asText()).isEqualTo(workOrderId.toString());
	}

	@Test
	void vendorAcceptsAndDeclinesAnOfferedWorkOrder() throws Exception {
		Fixture f = activeLease("P6-103", "p6.tenant103@example.com");
		String admin = f.admin();
		UUID vendorId = createVendor(admin, f.propertyId(), "Leak Stopper", "leak.stopper@example.com");
		String vendorToken = vendorToken(admin, f.propertyId(), vendorId);

		UUID workOrderId = createWorkOrder(admin, f.propertyId(), f.unitId(), "Leaking tap");
		triage(admin, f.propertyId(), workOrderId);
		assignVendor(admin, f.propertyId(), workOrderId, vendorId);

		JsonNode accepted = body(mvc.perform(post("/api/v1/portal/vendor/work-orders/"
						+ workOrderId + "/accept")
						.header("Authorization", bearer(vendorToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(accepted.get("vendorId").asText()).isEqualTo(vendorId.toString());

		JsonNode declined = body(mvc.perform(post("/api/v1/portal/vendor/work-orders/"
						+ workOrderId + "/decline")
						.header("Authorization", bearer(vendorToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("note", "Out of area"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(declined.get("status").asText()).isEqualTo("TRIAGED");
		assertThat(declined.get("vendorId").isNull()).isTrue();
	}

	@Test
	void vendorInvoiceApprovesPostsAndAges() throws Exception {
		Fixture f = activeLease("P6-104", "p6.tenant104@example.com");
		String admin = f.admin();
		UUID vendorId = createVendor(admin, f.propertyId(), "Parts Depot", "parts.depot@example.com");

		Map<String, Object> invoice = new HashMap<>();
		invoice.put("invoiceNo", "INV-001");
		invoice.put("amount", new BigDecimal("1000"));
		invoice.put("gstAmount", new BigDecimal("180"));
		invoice.put("tdsAmount", new BigDecimal("100"));
		invoice.put("invoiceDate", LocalDate.now().minusDays(45).toString());
		invoice.put("dueOn", LocalDate.now().minusDays(15).toString());
		JsonNode created = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/vendors/"
						+ vendorId + "/invoices")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(invoice)))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(created.get("status").asText()).isEqualTo("RECEIVED");
		assertThat(created.get("payableAmount").decimalValue()).isEqualByComparingTo("1080");
		String invoiceId = created.get("id").asText();

		JsonNode approved = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/vendor-invoices/" + invoiceId + "/approve")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
		assertThat(approved.get("journalEntryId").isNull()).isFalse();

		JsonNode aging = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/vendor-payables/aging")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(aging.get("total").decimalValue()).isEqualByComparingTo("1080");
		assertThat(aging.get("rows").get(0).get("days1To30").decimalValue())
				.isEqualByComparingTo("1080");

		JsonNode paid = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/vendor-invoices/" + invoiceId + "/pay")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"paidOn", LocalDate.now().toString(),
								"method", "BANK_TRANSFER",
								"reference", "UTR-VENDOR-1"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(paid.get("status").asText()).isEqualTo("PAID");
		assertThat(paid.get("paidOn").asText()).isEqualTo(LocalDate.now().toString());
	}

	@Test
	void paidVendorInvoiceRequiresReferenceAndCannotBeCancelled() throws Exception {
		Fixture f = activeLease("P6-105", "p6.tenant105@example.com");
		String admin = f.admin();
		UUID vendorId = createVendor(admin, f.propertyId(), "No Ref Ltd", "no.ref@example.com");
		String invoiceId = createInvoice(admin, f.propertyId(), vendorId, "INV-NOREF", "500");
		approveInvoice(admin, f.propertyId(), invoiceId);

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/vendor-invoices/"
						+ invoiceId + "/pay")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"paidOn", LocalDate.now().toString(),
								"method", "BANK_TRANSFER"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PAYMENT_REFERENCE_REQUIRED"));

		payInvoice(admin, f.propertyId(), invoiceId, "UTR-2");
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/vendor-invoices/"
						+ invoiceId + "/cancel")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVOICE_ALREADY_PAID"));
	}

	@Test
	void workOrderPhotoIsStoredAndUnitHistoryReportsCost() throws Exception {
		Fixture f = activeLease("P6-106", "p6.tenant106@example.com");
		String admin = f.admin();
		UUID workOrderId = createWorkOrder(admin, f.propertyId(), f.unitId(), "Broken window");
		triage(admin, f.propertyId(), workOrderId);

		MockMultipartFile photo = new MockMultipartFile("file", "window.jpg", "image/jpeg",
				"fake-jpeg-bytes".getBytes());
		JsonNode uploaded = body(mvc.perform(multipart("/api/v1/properties/" + f.propertyId()
						+ "/work-orders/" + workOrderId + "/attachments")
						.file(photo)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(uploaded.get("fileName").asText()).isEqualTo("window.jpg");

		JsonNode attachments = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/work-orders/" + workOrderId + "/attachments")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(attachments.size()).isEqualTo(1);

		Map<String, Object> cost = new HashMap<>();
		cost.put("labourCost", new BigDecimal("700"));
		cost.put("materialsCost", new BigDecimal("300"));
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders/"
						+ workOrderId + "/cost")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(cost)))
				.andExpect(status().isOk());

		JsonNode history = body(mvc.perform(get("/api/v1/properties/" + f.propertyId()
						+ "/units/" + f.unitId() + "/history")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(history.get("unitId").asText()).isEqualTo(f.unitId().toString());
		assertThat(history.get("workOrderIds").size()).isEqualTo(1);
		assertThat(history.get("totalCost").decimalValue()).isEqualByComparingTo("1000");
	}

	@Test
	void preventiveMaintenanceGeneratesDueWorkOrdersIdempotently() throws Exception {
		Fixture f = activeLease("P6-107", "p6.tenant107@example.com");
		String admin = f.admin();

		Map<String, Object> asset = new HashMap<>();
		asset.put("name", "Lift 1");
		asset.put("category", "LIFT");
		asset.put("unitId", f.unitId());
		JsonNode createdAsset = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/assets")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(asset)))
				.andExpect(status().isCreated())
				.andReturn());
		String assetId = createdAsset.get("id").asText();

		Map<String, Object> schedule = new HashMap<>();
		schedule.put("title", "Lift quarterly service");
		schedule.put("category", "APPLIANCE");
		schedule.put("cadenceDays", 90);
		schedule.put("nextDueOn", LocalDate.now().toString());
		schedule.put("unitId", f.unitId());
		schedule.put("assetId", assetId);
		JsonNode created = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/maintenance-schedules")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(schedule)))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(created.get("active").asBoolean()).isTrue();

		JsonNode firstRun = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/maintenance-schedules/generate-due")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(firstRun.get("generated").asInt()).isEqualTo(1);

		JsonNode secondRun = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/maintenance-schedules/generate-due")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(secondRun.get("generated").asInt()).isZero();
	}

	@Test
	void technicianTaskListShowsAssignedOpenWorkOrders() throws Exception {
		Fixture f = activeLease("P6-108", "p6.tenant108@example.com");
		String admin = f.admin();
		MvcResult technician = createUser(admin, "tech.p6@example.com", java.util.Set.of("TECHNICIAN"),
				java.util.Set.of(f.propertyId()));
		String technicianToken = acceptInvitation(invitationToken(technician), VALID_PASSWORD);
		UUID technicianId = idOf(technician);

		UUID workOrderId = createWorkOrder(admin, f.propertyId(), f.unitId(), "AC service");
		triage(admin, f.propertyId(), workOrderId);
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders/"
						+ workOrderId + "/assign")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("assignedUserId", technicianId))))
				.andExpect(status().isOk());

		JsonNode tasks = body(mvc.perform(get("/api/v1/me/work-orders")
						.header("Authorization", bearer(technicianToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(tasks.get("items").size()).isEqualTo(1);
		assertThat(tasks.get("items").get(0).get("id").asText()).isEqualTo(workOrderId.toString());
	}

	// ---- Helpers -------------------------------------------------------

	private UUID createVendor(String admin, UUID propertyId, String name, String email) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("legalName", name);
		body.put("contactName", "Contact " + name);
		body.put("phone", "+91 90000 00000");
		body.put("email", email);
		body.put("category", "PLUMBING");
		body.put("pan", "ABCDE1234F");
		body.put("gstin", "29ABCDE1234F1Z5");
		return idOf(mvc.perform(post("/api/v1/properties/" + propertyId + "/vendors")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn());
	}

	private String vendorToken(String admin, UUID propertyId, UUID vendorId) throws Exception {
		MvcResult invite = mvc.perform(post("/api/v1/properties/" + propertyId + "/vendors/"
						+ vendorId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		return acceptInvitation(invitationToken(invite), VALID_PASSWORD);
	}

	private UUID createWorkOrder(String admin, UUID propertyId, UUID unitId, String title) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("unitId", unitId);
		body.put("category", "PLUMBING");
		body.put("title", title);
		JsonNode created = body(mvc.perform(post("/api/v1/properties/" + propertyId + "/work-orders")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn());
		return UUID.fromString(created.get("workOrder").get("id").asText());
	}

	private void triage(String admin, UUID propertyId, UUID workOrderId) throws Exception {
		mvc.perform(post("/api/v1/properties/" + propertyId + "/work-orders/" + workOrderId + "/triage")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("priority", "HIGH", "note", "Triage"))))
				.andExpect(status().isOk());
	}

	private void assignVendor(String admin, UUID propertyId, UUID workOrderId, UUID vendorId)
			throws Exception {
		mvc.perform(post("/api/v1/properties/" + propertyId + "/work-orders/" + workOrderId + "/assign")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("vendorId", vendorId))))
				.andExpect(status().isOk());
	}

	private String quotesPath(UUID propertyId, UUID workOrderId) {
		return "/api/v1/properties/" + propertyId + "/work-orders/" + workOrderId + "/quotes";
	}

	private String createInvoice(String admin, UUID propertyId, UUID vendorId, String invoiceNo,
			String amount) throws Exception {
		Map<String, Object> invoice = new HashMap<>();
		invoice.put("invoiceNo", invoiceNo);
		invoice.put("amount", new BigDecimal(amount));
		invoice.put("invoiceDate", LocalDate.now().toString());
		return body(mvc.perform(post("/api/v1/properties/" + propertyId + "/vendors/" + vendorId
						+ "/invoices")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(invoice)))
				.andExpect(status().isCreated())
				.andReturn()).get("id").asText();
	}

	private void approveInvoice(String admin, UUID propertyId, String invoiceId) throws Exception {
		mvc.perform(post("/api/v1/properties/" + propertyId + "/vendor-invoices/" + invoiceId
						+ "/approve")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk());
	}

	private void payInvoice(String admin, UUID propertyId, String invoiceId, String reference)
			throws Exception {
		mvc.perform(post("/api/v1/properties/" + propertyId + "/vendor-invoices/" + invoiceId + "/pay")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"paidOn", LocalDate.now().toString(),
								"method", "BANK_TRANSFER",
								"reference", reference))))
				.andExpect(status().isOk());
	}
}
