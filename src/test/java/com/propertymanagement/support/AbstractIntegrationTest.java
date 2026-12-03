package com.propertymanagement.support;

import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.iam.service.TotpService;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class AbstractIntegrationTest {

	protected static final String ADMIN_EMAIL = "admin@example.com";
	protected static final String ADMIN_PASSWORD = "ChangeMe123!";
	protected static final String VALID_PASSWORD = "Str0ngPassw0rd!";

	@Autowired
	protected MockMvc mvc;

	@Autowired
	protected ObjectMapper json;

	@Autowired
	protected AppUserRepository userRepository;

	@Autowired
	protected PropertyRepository propertyRepository;

	@Autowired
	protected TotpService totpService;

	protected String login(String email, String password) throws Exception {
		return login(email, password, null);
	}

	protected String login(String email, String password, String otp) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("email", email);
		body.put("password", password);
		if (otp != null) {
			body.put("otp", otp);
		}
		MvcResult result = mvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isOk())
				.andReturn();
		return token(result);
	}

	protected String loginAdmin() throws Exception {
		return login(ADMIN_EMAIL, ADMIN_PASSWORD);
	}

	protected String token(MvcResult result) throws Exception {
		JsonNode node = json.readTree(result.getResponse().getContentAsString());
		return node.get("accessToken").asText();
	}

	protected String invitationToken(MvcResult result) throws Exception {
		JsonNode node = json.readTree(result.getResponse().getContentAsString());
		return node.get("invitationToken").asText();
	}

	protected UUID idOf(MvcResult result) throws Exception {
		JsonNode node = json.readTree(result.getResponse().getContentAsString());
		JsonNode target = node.has("user") ? node.get("user") : node;
		return UUID.fromString(target.get("id").asText());
	}

	protected MvcResult createUser(String adminToken, String email, Set<String> roles, Set<UUID> propertyIds)
			throws Exception {
		return mvc.perform(post("/api/v1/users")
						.header("Authorization", bearer(adminToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"email", email,
								"fullName", "Test User",
								"roleCodes", roles,
								"propertyIds", propertyIds))))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected String acceptInvitation(String invitationToken, String password) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/invitations/accept")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of(
								"token", invitationToken,
								"password", password))))
				.andExpect(status().isOk())
				.andReturn();
		return token(result);
	}

	protected MvcResult createProperty(String token, String name) throws Exception {
		Map<String, Object> body = new java.util.HashMap<>();
		body.put("name", name);
		body.put("addressLine1", "12 MG Road");
		body.put("locality", "Indiranagar");
		body.put("city", "Bengaluru");
		body.put("state", "Karnataka");
		body.put("pinCode", "560038");
		body.put("propertyType", "APARTMENT");
		body.put("depositMonths", 2);
		body.put("dueDay", 5);
		body.put("graceDays", 3);
		body.put("approvalThreshold", 10000);
		return mvc.perform(post("/api/v1/properties")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected String bearer(String token) {
		return "Bearer " + token;
	}

	protected MvcResult createOwner(String token, String legalName) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("entityType", "INDIVIDUAL");
		body.put("legalName", legalName);
		body.put("email", legalName.toLowerCase().replaceAll("[^a-z0-9]", ".") + "@example.com");
		body.put("phone", "+91 98765 43210");
		body.put("pan", "ABCDE1234F");
		return mvc.perform(post("/api/v1/owners")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected MvcResult createBuilding(String token, UUID propertyId, String name) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("name", name);
		body.put("floors", 3);
		body.put("yearBuilt", 2015);
		return mvc.perform(post("/api/v1/properties/" + propertyId + "/buildings")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected MvcResult createUnit(String token, UUID propertyId, String label) throws Exception {
		return createUnit(token, propertyId, label, null);
	}

	protected MvcResult createUnit(String token, UUID propertyId, String label, UUID buildingId) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("label", label);
		if (buildingId != null) {
			body.put("buildingId", buildingId);
		}
		body.put("beds", 2);
		body.put("baths", 2);
		body.put("sqft", 1000);
		body.put("marketRent", 25000);
		body.put("furnishing", "SEMI_FURNISHED");
		return mvc.perform(post("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected MvcResult createOwnership(String token, UUID propertyId, UUID ownerId, String sharePct)
			throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("ownerId", ownerId);
		body.put("sharePct", new java.math.BigDecimal(sharePct));
		body.put("effectiveFrom", java.time.LocalDate.now().minusMonths(1).toString());
		return mvc.perform(post("/api/v1/properties/" + propertyId + "/ownerships")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected MvcResult createLease(String token, UUID propertyId, UUID unitId) throws Exception {
		return createLease(token, propertyId, unitId,
				java.time.LocalDate.now(), java.time.LocalDate.now().plusMonths(11), false,
				new java.math.BigDecimal("50000"));
	}

	protected MvcResult createLease(String token, UUID propertyId, UUID unitId,
			java.time.LocalDate startOn, java.time.LocalDate endOn, boolean tdsApplicable,
			java.math.BigDecimal depositAmount) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("unitId", unitId);
		body.put("agreementType", "ELEVEN_MONTH");
		body.put("startOn", startOn.toString());
		body.put("endOn", endOn.toString());
		body.put("rentAmount", 25000);
		body.put("dueDay", 5);
		body.put("depositAmount", depositAmount);
		body.put("depositMonths", 2);
		body.put("noticeDays", 30);
		body.put("tdsApplicable", tdsApplicable);
		return mvc.perform(post("/api/v1/properties/" + propertyId + "/leases")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected MvcResult addParty(String token, UUID propertyId, UUID leaseId, String role,
			String email, boolean portalAccess, String pan) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("partyRole", role);
		body.put("fullName", "Test Tenant");
		body.put("email", email);
		body.put("phone", "+91 98765 43210");
		body.put("idType", "AADHAAR");
		body.put("idNumber", "123412341234");
		if (pan != null) {
			body.put("pan", pan);
		}
		body.put("policeVerificationStatus", "VERIFIED");
		body.put("portalAccess", portalAccess);
		return mvc.perform(post("/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/parties")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	protected MvcResult addPrimaryTenant(String token, UUID propertyId, UUID leaseId,
			String email, boolean portalAccess) throws Exception {
		return addParty(token, propertyId, leaseId, "PRIMARY_TENANT", email, portalAccess, "ABCDE1234F");
	}

	protected String activateLease(String token, UUID propertyId, UUID leaseId) throws Exception {
		MvcResult result = mvc.perform(post(
						"/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/activate")
						.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("status").asText();
	}
}
