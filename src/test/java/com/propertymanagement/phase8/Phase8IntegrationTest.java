package com.propertymanagement.phase8;

import com.propertymanagement.billing.BillingTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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

class Phase8IntegrationTest extends BillingTestSupport {

	@Test
	void leaseCanBeSentForESignAndESignCompleted() throws Exception {
		Fixture f = activeLease("P8-101", "p8.tenant101@example.com");
		String admin = f.admin();
		UUID documentId = uploadLeaseDocument(admin, f.propertyId(), f.leaseId());

		JsonNode requested = body(mvc.perform(post(esignPath(f.propertyId(), f.leaseId()))
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"documentId", documentId.toString(),
								"signerEmails", java.util.List.of("owner@example.com",
										"p8.tenant101@example.com")))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(requested.get("status").asText()).isEqualTo("REQUESTED");
		assertThat(requested.get("provider").asText()).isEqualTo("dummy");
		assertThat(requested.get("envelopeId").asText()).startsWith("dummy_env_");
		assertThat(requested.get("signingUrl").asText()).contains("esign.local");
		String requestId = requested.get("id").asText();

		JsonNode completed = body(mvc.perform(post(esignPath(f.propertyId(), f.leaseId())
						+ "/" + requestId + "/complete")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(completed.get("status").asText()).isEqualTo("COMPLETED");
		assertThat(completed.get("completedAt").isNull()).isFalse();

		JsonNode list = body(mvc.perform(get(esignPath(f.propertyId(), f.leaseId()))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(list.size()).isEqualTo(1);
		assertThat(list.get(0).get("status").asText()).isEqualTo("COMPLETED");
	}

	@Test
	void eStampIsIssuedForTheLease() throws Exception {
		Fixture f = activeLease("P8-102", "p8.tenant102@example.com");
		String admin = f.admin();
		String path = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId() + "/estamp";

		JsonNode issued = body(mvc.perform(post(path)
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"stampDuty", new BigDecimal("500"),
								"state", "Karnataka",
								"article", "Lease"))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(issued.get("status").asText()).isEqualTo("ISSUED");
		assertThat(issued.get("certificateNo").asText()).startsWith("DUMMY-ESTAMP-");
		assertThat(issued.get("stampDuty").decimalValue()).isEqualByComparingTo("500");

		JsonNode list = body(mvc.perform(get(path).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(list.size()).isEqualTo(1);
	}

	@Test
	void screeningRequiresActiveCreditCheckConsent() throws Exception {
		Fixture f = activeLease("P8-103", "p8.tenant103@example.com");
		String admin = f.admin();
		String tenant = tenantToken(f);
		String path = "/api/v1/properties/" + f.propertyId() + "/leases/" + f.leaseId()
				+ "/screening";

		mvc.perform(post(path).header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SCREENING_CONSENT_REQUIRED"));

		JsonNode consent = body(mvc.perform(post("/api/v1/portal/consents")
						.header("Authorization", bearer(tenant))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"purpose", "CREDIT_CHECK",
								"noticeVersion", "2026.1",
								"channel", "PORTAL"))))
				.andExpect(status().isCreated())
				.andReturn());

		JsonNode report = body(mvc.perform(post(path)
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"consentRecordId", consent.get("id").asText()))))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(report.get("status").asText()).isEqualTo("COMPLETED");
		assertThat(report.get("provider").asText()).isEqualTo("dummy");
		assertThat(report.get("score").asInt()).isEqualTo(742);
		assertThat(report.get("recommendation").asText()).isEqualTo("PROCEED");
		assertThat(report.get("consentRecordId").asText()).isEqualTo(consent.get("id").asText());

		JsonNode list = body(mvc.perform(get(path).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(list.size()).isEqualTo(1);
	}

	@Test
	void payoutIsSplitAcrossInvestorsByShare() throws Exception {
		Fixture f = activeLease("P8-104", "p8.tenant104@example.com");
		String admin = f.admin();
		UUID ownerId = idOf(createOwner(admin, "Sunrise Holdings"));

		addInvestor(admin, ownerId, "Asha Rao", "60");
		addInvestor(admin, ownerId, "Bala Rao", "40");

		Map<String, Object> payoutBody = new HashMap<>();
		payoutBody.put("amount", new BigDecimal("10000"));
		payoutBody.put("method", "BANK_TRANSFER");
		payoutBody.put("scheduledFor", LocalDate.now().toString());
		UUID payoutId = idOf(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/owners/"
						+ ownerId + "/payouts")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(payoutBody)))
				.andExpect(status().isCreated())
				.andReturn());

		JsonNode generated = body(mvc.perform(post("/api/v1/properties/" + f.propertyId()
						+ "/owners/" + ownerId + "/distributions/payouts/" + payoutId + "/generate")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(generated.get("total").decimalValue()).isEqualByComparingTo("10000");
		assertThat(generated.get("rows").size()).isEqualTo(2);
		assertThat(generated.get("rows").get(0).get("amount").decimalValue())
				.isEqualByComparingTo("6000");
		assertThat(generated.get("rows").get(1).get("amount").decimalValue())
				.isEqualByComparingTo("4000");

		String distributionId = generated.get("rows").get(0).get("id").asText();
		JsonNode paid = body(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/owners/"
						+ ownerId + "/distributions/" + distributionId + "/pay")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"paidOn", LocalDate.now().toString(),
								"reference", "UTR-DIST-1"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(paid.get("status").asText()).isEqualTo("PAID");

		JsonNode list = body(mvc.perform(get("/api/v1/properties/" + f.propertyId() + "/owners/"
						+ ownerId + "/distributions")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(list.size()).isEqualTo(2);
	}

	@Test
	void distributionRequiresSharesToTotalOneHundredPercent() throws Exception {
		Fixture f = activeLease("P8-105", "p8.tenant105@example.com");
		String admin = f.admin();
		UUID ownerId = idOf(createOwner(admin, "Incomplete Holdings"));
		addInvestor(admin, ownerId, "Only Investor", "75");

		Map<String, Object> payoutBody = new HashMap<>();
		payoutBody.put("amount", new BigDecimal("5000"));
		payoutBody.put("method", "UPI");
		UUID payoutId = idOf(mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/owners/"
						+ ownerId + "/payouts")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(payoutBody)))
				.andExpect(status().isCreated())
				.andReturn());

		mvc.perform(post("/api/v1/properties/" + f.propertyId() + "/owners/" + ownerId
						+ "/distributions/payouts/" + payoutId + "/generate")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVESTOR_SHARES_INCOMPLETE"));
	}

	@Test
	void accountingExportsProduceTallyXmlAndZohoCsv() throws Exception {
		Fixture f = activeLease("P8-106", "p8.tenant106@example.com");
		String admin = f.admin();
		String base = "/api/v1/properties/" + f.propertyId() + "/accounting-export";

		MvcResult tally = mvc.perform(get(base + "/tally").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(tally.getResponse().getContentType()).contains("xml");
		assertThat(tally.getResponse().getContentAsString()).contains("<ENVELOPE>");

		MvcResult zoho = mvc.perform(get(base + "/zoho").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(zoho.getResponse().getContentType()).contains("csv");
		assertThat(zoho.getResponse().getContentAsString())
				.contains("Entry Number,Date,Account Code");
	}

	private UUID uploadLeaseDocument(String admin, UUID propertyId, UUID leaseId) throws Exception {
		MockMultipartFile file = new MockMultipartFile("file", "agreement.pdf", "application/pdf",
				"%PDF-1.7 agreement".getBytes(StandardCharsets.UTF_8));
		return idOf(mvc.perform(multipart("/api/v1/properties/" + propertyId + "/leases/" + leaseId
						+ "/documents")
						.file(file)
						.param("classification", "EXECUTED_AGREEMENT")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andReturn());
	}

	private void addInvestor(String admin, UUID ownerId, String name, String sharePct) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("name", name);
		body.put("email", name.toLowerCase().replaceAll("[^a-z0-9]", ".") + "@example.com");
		body.put("pan", "ABCDE1234F");
		body.put("sharePct", new BigDecimal(sharePct));
		mvc.perform(post("/api/v1/owners/" + ownerId + "/investors")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated());
	}

	private String esignPath(UUID propertyId, UUID leaseId) {
		return "/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/esign";
	}
}
