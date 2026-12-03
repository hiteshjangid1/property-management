package com.propertymanagement.owner;

import com.propertymanagement.billing.BillingTestSupport;
import com.propertymanagement.owner.service.OwnerPeriods;
import com.propertymanagement.portfolio.domain.Ownership;
import com.propertymanagement.portfolio.repository.OwnershipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OwnerPortalIntegrationTest extends BillingTestSupport {

	@Autowired
	private OwnershipRepository ownershipRepository;

	@Test
	void generatesPublishesAndTracesAStatement() throws Exception {
		Fixture f = activeLease("P5-101", "p5.tenant101@example.com");
		UUID ownerId = ownerIdOf(f.propertyId());
		rentRun(f, THIS_MONTH);

		JsonNode generated = generate(f.admin(), f.propertyId(), ownerId, THIS_MONTH);
		assertThat(generated.size()).isEqualTo(1);
		JsonNode summary = generated.get(0);
		assertThat(summary.get("status").asText()).isEqualTo("DRAFT");
		assertThat(summary.get("grossIncome").decimalValue()).isEqualByComparingTo("27000");
		assertThat(summary.get("expenses").decimalValue()).isEqualByComparingTo("0");
		assertThat(summary.get("netToOwner").decimalValue()).isEqualByComparingTo("27000");
		assertThat(summary.get("periodStart").asText()).isEqualTo(THIS_MONTH.atDay(1).toString());
		assertThat(summary.get("periodEnd").asText()).isEqualTo(THIS_MONTH.atEndOfMonth().toString());

		String statementId = summary.get("id").asText();
		JsonNode detail = statementDetail(f.admin(), f.propertyId(), ownerId, statementId);
		assertThat(detail.get("lines").size()).isEqualTo(2);

		String lineId = detail.get("lines").get(0).get("id").asText();
		JsonNode source = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/owners/"
						+ ownerId + "/statements/" + statementId + "/lines/" + lineId)
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(source.get("line").get("sourceType").asText()).isEqualTo("INVOICE");
		assertThat(source.get("journalEntry").isNull()).isFalse();
		assertThat(source.get("journalEntry").get("lines").size()).isGreaterThanOrEqualTo(3);

		JsonNode published = publish(f.admin(), f.propertyId(), ownerId, statementId);
		assertThat(published.get("statement").get("status").asText()).isEqualTo("PUBLISHED");
		assertThat(published.get("statement").get("publishedAt").isNull()).isFalse();

		JsonNode publishedAgain = publish(f.admin(), f.propertyId(), ownerId, statementId);
		assertThat(publishedAgain.get("statement").get("status").asText()).isEqualTo("PUBLISHED");

		MvcResult pdf = mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/owners/" + ownerId
						+ "/statements/" + statementId + "/pdf")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.APPLICATION_PDF))
				.andReturn();
		assertThat(pdf.getResponse().getContentAsByteArray()).startsWith("%PDF".getBytes());
	}

	@Test
	void splitsStatementsWhenOwnershipChangesMidMonth() throws Exception {
		Fixture f = activeLease("P5-102", "p5.tenant102@example.com");
		UUID ownerA = ownerIdOf(f.propertyId());
		Ownership shareA = ownershipRepository.findAllByPropertyIdOrderByEffectiveFromAsc(f.propertyId()).get(0);
		shareA.setEffectiveTo(THIS_MONTH.atDay(14));
		ownershipRepository.saveAndFlush(shareA);

		UUID ownerB = idOf(createOwner(f.admin(), "Owner P5-102B"));
		Map<String, Object> secondShare = new HashMap<>();
		secondShare.put("ownerId", ownerB);
		secondShare.put("sharePct", 100);
		secondShare.put("effectiveFrom", THIS_MONTH.atDay(15).toString());
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/ownerships")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(secondShare)))
				.andExpect(status().isCreated());

		rentRun(f, THIS_MONTH);

		JsonNode first = generate(f.admin(), f.propertyId(), ownerA, THIS_MONTH).get(0);
		assertThat(first.get("periodStart").asText()).isEqualTo(THIS_MONTH.atDay(1).toString());
		assertThat(first.get("periodEnd").asText()).isEqualTo(THIS_MONTH.atDay(14).toString());
		assertThat(first.get("grossIncome").decimalValue()).isEqualByComparingTo("27000");

		JsonNode second = generate(f.admin(), f.propertyId(), ownerB, THIS_MONTH).get(0);
		assertThat(second.get("periodStart").asText()).isEqualTo(THIS_MONTH.atDay(15).toString());
		assertThat(second.get("periodEnd").asText()).isEqualTo(THIS_MONTH.atEndOfMonth().toString());
		assertThat(second.get("grossIncome").decimalValue()).isEqualByComparingTo("0");
	}

	@Test
	void statementShowsFeeGstAndTdsCredit() throws Exception {
		Fixture f = activeLease("P5-103", "p5.tenant103@example.com");
		UUID ownerId = ownerIdOf(f.propertyId());
		Map<String, Object> agreement = new HashMap<>();
		agreement.put("feeType", "FLAT_MONTHLY");
		agreement.put("rate", 5000);
		agreement.put("minimumFee", 0);
		agreement.put("gstRate", 18);
		agreement.put("approvalThreshold", 10000);
		agreement.put("effectiveFrom", LAST_MONTH.atDay(1).toString());
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/fee-agreements")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(agreement)))
				.andExpect(status().isCreated());

		rentRun(f, THIS_MONTH);
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/management-fees")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("period", LAST_MONTH.toString()))))
				.andExpect(status().isCreated());
		recordReceipt(f, "TDS_CERTIFICATE", "500", "TDS-CERT-1", "tds-cert-1");

		JsonNode summary = generate(f.admin(), f.propertyId(), ownerId, THIS_MONTH).get(0);
		assertThat(summary.get("grossIncome").decimalValue()).isEqualByComparingTo("27000");
		assertThat(summary.get("managementFee").decimalValue()).isEqualByComparingTo("5000");
		assertThat(summary.get("gstOnFee").decimalValue()).isEqualByComparingTo("900");
		assertThat(summary.get("tdsCredit").decimalValue()).isEqualByComparingTo("500");
		assertThat(summary.get("netToOwner").decimalValue()).isEqualByComparingTo("21100");

		JsonNode detail = statementDetail(f.admin(), f.propertyId(), ownerId,
				summary.get("id").asText());
		boolean fee = false;
		boolean gst = false;
		boolean tds = false;
		for (JsonNode line : detail.get("lines")) {
			String type = line.get("lineType").asText();
			fee = fee || "MANAGEMENT_FEE".equals(type);
			gst = gst || "GST".equals(type);
			tds = tds || "TDS".equals(type);
		}
		assertThat(fee).isTrue();
		assertThat(gst).isTrue();
		assertThat(tds).isTrue();
	}

	@Test
	void ownerExpenseAboveThresholdNeedsApprovalAndPostsWhenApproved() throws Exception {
		Fixture f = activeLease("P5-104", "p5.tenant104@example.com");
		UUID ownerId = ownerIdOf(f.propertyId());
		rentRun(f, THIS_MONTH);

		String workOrderId = completeWorkOrder(f, "13000", "0");
		JsonNode approvals = approvals(f.admin(), f.propertyId());
		assertThat(approvals.size()).isEqualTo(1);
		JsonNode approval = approvals.get(0);
		assertThat(approval.get("status").asText()).isEqualTo("PENDING");
		assertThat(approval.get("amount").decimalValue()).isEqualByComparingTo("13000");
		assertThat(approval.get("workOrderId").asText()).isEqualTo(workOrderId);

		JsonNode approved = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/expense-approvals/" + approval.get("id").asText() + "/approve")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("note", "Approved by staff"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
		assertThat(approved.get("journalEntryId").isNull()).isFalse();

		JsonNode summary = generate(f.admin(), f.propertyId(), ownerId, THIS_MONTH).get(0);
		assertThat(summary.get("expenses").decimalValue()).isEqualByComparingTo("13000");
		assertThat(summary.get("netToOwner").decimalValue()).isEqualByComparingTo("14000");
	}

	@Test
	void smallOwnerExpenseAutoApprovesAndPosts() throws Exception {
		Fixture f = activeLease("P5-105", "p5.tenant105@example.com");
		completeWorkOrder(f, "500", "250");

		JsonNode approvals = approvals(f.admin(), f.propertyId());
		assertThat(approvals.size()).isEqualTo(1);
		assertThat(approvals.get(0).get("status").asText()).isEqualTo("APPROVED");
		assertThat(approvals.get(0).get("journalEntryId").isNull()).isFalse();
		assertThat(approvals.get(0).get("note").asText()).contains("Auto-approved");
	}

	@Test
	void vendorWorkOrderIsExpensedOnceFromTheVendorInvoice() throws Exception {
		Fixture f = activeLease("P5-107", "p5.tenant107@example.com");
		UUID ownerId = ownerIdOf(f.propertyId());
		rentRun(f, THIS_MONTH);

		String vendorId = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/vendors")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"legalName", "Fix-It Plumbing",
								"category", "PLUMBING"))))
				.andExpect(status().isCreated())
				.andReturn()).get("id").asText();

		String workOrderId = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"category", "PLUMBING",
								"title", "Vendor repair " + UUID.randomUUID()))))
				.andExpect(status().isCreated())
				.andReturn()).get("workOrder").get("id").asText();
		String base = "/api/v1/properties/" + f.propertyId() + "/work-orders/" + workOrderId;

		mvc.perform(post(base + "/triage")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("priority", "HIGH", "note", "Triage"))))
				.andExpect(status().isOk());
		mvc.perform(post(base + "/assign")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("vendorId", vendorId))))
				.andExpect(status().isOk());
		mvc.perform(post(base + "/schedule")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"scheduledFor", java.time.Instant.now().plusSeconds(3600).toString()))))
				.andExpect(status().isOk());
		mvc.perform(post(base + "/start")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk());

		Map<String, Object> cost = new HashMap<>();
		cost.put("labourCost", new BigDecimal("1500"));
		cost.put("materialsCost", new BigDecimal("500"));
		cost.put("billableTo", "OWNER");
		mvc.perform(post(base + "/complete")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(cost)))
				.andExpect(status().isOk());

		// Vendor work is expensed from the invoice, so completion must not create an owner charge.
		assertThat(approvals(f.admin(), f.propertyId()).size()).isZero();

		String invoiceId = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/vendors/" + vendorId + "/invoices")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"invoiceNo", "VI-" + UUID.randomUUID(),
								"amount", new BigDecimal("2000"),
								"gstAmount", new BigDecimal("360"),
								"invoiceDate", LocalDate.now().toString(),
								"dueOn", LocalDate.now().plusDays(30).toString(),
								"workOrderId", workOrderId))))
				.andExpect(status().isCreated())
				.andReturn()).get("id").asText();
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/vendor-invoices/"
						+ invoiceId + "/approve")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk());

		JsonNode summary = generate(f.admin(), f.propertyId(), ownerId, THIS_MONTH).get(0);
		assertThat(summary.get("expenses").decimalValue()).isEqualByComparingTo("2000");
		assertThat(summary.get("netToOwner").decimalValue()).isEqualByComparingTo("25000");
	}

	@Test
	void ownerPortalShowsPublishedStatementsPayoutsAndYearEndPack() throws Exception {
		Fixture f = activeLease("P5-106", "p5.tenant106@example.com");
		UUID ownerId = ownerIdOf(f.propertyId());
		rentRun(f, THIS_MONTH);
		String statementId = generate(f.admin(), f.propertyId(), ownerId, THIS_MONTH)
				.get(0).get("id").asText();
		publish(f.admin(), f.propertyId(), ownerId, statementId);

		String ownerToken = ownerToken(f.admin(), ownerId);

		JsonNode portfolio = body(mvc.perform(get("/api/v1/portal/owner/portfolio")
						.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(portfolio.get("ownerId").asText()).isEqualTo(ownerId.toString());
		assertThat(portfolio.get("properties").size()).isEqualTo(1);
		assertThat(portfolio.get("monthIncome").decimalValue()).isEqualByComparingTo("27000");

		JsonNode statements = body(mvc.perform(get("/api/v1/portal/owner/statements")
						.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(statements.size()).isEqualTo(1);

		JsonNode payout = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/owners/"
						+ ownerId + "/payouts")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(payoutBody("27000", "UTR-123", statementId))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(payout.get("status").asText()).isEqualTo("PAID");
		assertThat(payout.get("reference").asText()).isEqualTo("UTR-123");
		assertThat(payout.get("journalEntryId").isNull()).isFalse();

		JsonNode portalPayouts = body(mvc.perform(get("/api/v1/portal/owner/payouts")
						.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(portalPayouts.size()).isEqualTo(1);
		assertThat(portalPayouts.get(0).get("reference").asText()).isEqualTo("UTR-123");

		String fy = OwnerPeriods.fyLabel(LocalDate.now());
		JsonNode yearEnd = body(mvc.perform(get("/api/v1/portal/owner/year-end")
						.param("fy", fy)
						.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(yearEnd.get("fy").asText()).isEqualTo(fy);
		assertThat(yearEnd.get("statements").size()).isEqualTo(1);
		assertThat(yearEnd.get("payouts").size()).isEqualTo(1);
		assertThat(yearEnd.get("income").size()).isGreaterThanOrEqualTo(1);

		UUID outsider = idOf(createOwner(f.admin(), "Owner P5-106 Outsider"));
		String outsiderToken = ownerToken(f.admin(), outsider);
		JsonNode outsiderStatements = body(mvc.perform(get("/api/v1/portal/owner/statements")
						.header("Authorization", bearer(outsiderToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(outsiderStatements.size()).isZero();
		mvc.perform(get("/api/v1/portal/owner/statements/" + statementId)
						.header("Authorization", bearer(outsiderToken)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("STATEMENT_NOT_FOUND"));
	}

	@Test
	void ownerApprovesPendingExpenseFromPortal() throws Exception {
		Fixture f = activeLease("P5-107", "p5.tenant107@example.com");
		UUID ownerId = ownerIdOf(f.propertyId());
		completeWorkOrder(f, "13000", "0");
		String ownerToken = ownerToken(f.admin(), ownerId);

		JsonNode approvals = body(mvc.perform(get("/api/v1/portal/owner/expense-approvals")
						.param("status", "PENDING")
						.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(approvals.size()).isEqualTo(1);
		String approvalId = approvals.get(0).get("id").asText();

		JsonNode decided = body(mvc.perform(post("/api/v1/portal/owner/expense-approvals/"
						+ approvalId + "/approve")
						.header("Authorization", bearer(ownerToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("note", "Please proceed"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(decided.get("status").asText()).isEqualTo("APPROVED");
		assertThat(decided.get("journalEntryId").isNull()).isFalse();
	}

	@Test
	void paidPayoutRequiresAReference() throws Exception {
		Fixture f = activeLease("P5-108", "p5.tenant108@example.com");
		UUID ownerId = ownerIdOf(f.propertyId());

		Map<String, Object> body = new HashMap<>();
		body.put("amount", 1000);
		body.put("method", "BANK_TRANSFER");
		body.put("paidOn", LocalDate.now().toString());
		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/owners/" + ownerId + "/payouts")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PAYOUT_REFERENCE_REQUIRED"));
	}

	// ---- Helpers -------------------------------------------------------

	private UUID ownerIdOf(UUID propertyId) {
		return ownershipRepository.findAllByPropertyIdOrderByEffectiveFromAsc(propertyId).stream()
				.filter(ownership -> ownership.getUnitId() == null)
				.findFirst()
				.orElseThrow()
				.getOwnerId();
	}

	private JsonNode generate(String admin, UUID propertyId, UUID ownerId, YearMonth period)
			throws Exception {
		return body(mvc.perform(post("/api/v1/properties/" + propertyId + "/owners/" + ownerId
						+ "/statements")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("period", period.toString()))))
				.andExpect(status().isCreated())
				.andReturn());
	}

	private JsonNode statementDetail(String admin, UUID propertyId, UUID ownerId, String statementId)
			throws Exception {
		return body(mvc.perform(get("/api/v1/properties/" + propertyId + "/owners/" + ownerId
						+ "/statements/" + statementId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
	}

	private JsonNode publish(String admin, UUID propertyId, UUID ownerId, String statementId)
			throws Exception {
		return body(mvc.perform(post("/api/v1/properties/" + propertyId + "/owners/" + ownerId
						+ "/statements/" + statementId + "/publish")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
	}

	private JsonNode approvals(String admin, UUID propertyId) throws Exception {
		return body(mvc.perform(get("/api/v1/properties/" + propertyId + "/expense-approvals")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
	}

	private String completeWorkOrder(Fixture f, String labour, String materials) throws Exception {
		JsonNode created = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/work-orders")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"category", "PLUMBING",
								"title", "Owner billable repair " + UUID.randomUUID()))))
				.andExpect(status().isCreated())
				.andReturn()).get("workOrder");
		String workOrderId = created.get("id").asText();
		String base = "/api/v1/properties/" + f.propertyId() + "/work-orders/" + workOrderId;

		mvc.perform(post(base + "/triage")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("priority", "HIGH", "note", "Triage"))))
				.andExpect(status().isOk());
		mvc.perform(post(base + "/assign")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("vendorName", "Fix-It"))))
				.andExpect(status().isOk());
		mvc.perform(post(base + "/schedule")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"scheduledFor", java.time.Instant.now().plusSeconds(3600).toString()))))
				.andExpect(status().isOk());
		mvc.perform(post(base + "/start")
						.header("Authorization", bearer(f.admin())))
				.andExpect(status().isOk());

		Map<String, Object> cost = new HashMap<>();
		cost.put("labourCost", new BigDecimal(labour));
		cost.put("materialsCost", new BigDecimal(materials));
		cost.put("billableTo", "OWNER");
		cost.put("note", "Completed");
		mvc.perform(post(base + "/complete")
						.header("Authorization", bearer(f.admin()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(cost)))
				.andExpect(status().isOk());
		return workOrderId;
	}

	private String ownerToken(String admin, UUID ownerId) throws Exception {
		MvcResult invite = mvc.perform(post("/api/v1/owners/" + ownerId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		return acceptInvitation(invitationToken(invite), VALID_PASSWORD);
	}

	private Map<String, Object> payoutBody(String amount, String reference, String statementId) {
		Map<String, Object> body = new HashMap<>();
		body.put("amount", new BigDecimal(amount));
		body.put("method", "BANK_TRANSFER");
		body.put("reference", reference);
		body.put("paidOn", LocalDate.now().toString());
		if (statementId != null) {
			body.put("statementId", statementId);
		}
		return body;
	}
}
