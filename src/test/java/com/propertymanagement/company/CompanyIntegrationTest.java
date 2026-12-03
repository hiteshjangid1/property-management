package com.propertymanagement.company;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CompanyIntegrationTest extends AbstractIntegrationTest {

	@Test
	void defaultCompanyProfileIsSeeded() throws Exception {
		String admin = loginAdmin();
		mvc.perform(get("/api/v1/company").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.legalName").isNotEmpty())
				.andExpect(jsonPath("$.currency").value("INR"))
				.andExpect(jsonPath("$.timezone").value("Asia/Kolkata"))
				.andExpect(jsonPath("$.fyStartMonth").value(4));
	}

	@Test
	void adminCanUpdateCompanyProfile() throws Exception {
		String admin = loginAdmin();
		mvc.perform(put("/api/v1/company")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(companyPayload())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.legalName").value("Acme Estates Pvt Ltd"))
				.andExpect(jsonPath("$.gstin").value("29ABCDE1234F1Z5"))
				.andExpect(jsonPath("$.signatoryName").value("Asha Rao"))
				.andExpect(jsonPath("$.signatoryDesignation").value("Director"))
				.andExpect(jsonPath("$.fyStartMonth").value(4));
	}

	@Test
	void panIsMaskedInResponses() throws Exception {
		String admin = loginAdmin();
		mvc.perform(put("/api/v1/company")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(companyPayload())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.panMasked").value("XXXXX1234F"));
	}

	@Test
	void managerCanReadButNotWriteCompany() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "company.manager@example.com", Set.of("MANAGER"), Set.of());
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/company").header("Authorization", bearer(manager)))
				.andExpect(status().isOk());

		mvc.perform(put("/api/v1/company")
						.header("Authorization", bearer(manager))
						.contentType("application/json")
						.content(json.writeValueAsString(companyPayload())))
				.andExpect(status().isForbidden());
	}

	@Test
	void invalidFiscalYearStartMonthIsRejected() throws Exception {
		String admin = loginAdmin();
		Map<String, Object> payload = companyPayload();
		payload.put("fyStartMonth", 13);

		mvc.perform(put("/api/v1/company")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(payload)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	private Map<String, Object> companyPayload() {
		Map<String, Object> body = new HashMap<>();
		body.put("legalName", "Acme Estates Pvt Ltd");
		body.put("gstin", "29ABCDE1234F1Z5");
		body.put("pan", "ABCDE1234F");
		body.put("address", "1 Residency Road");
		body.put("state", "Karnataka");
		body.put("phone", "+91 80 1234 5678");
		body.put("email", "ops@acme.example");
		body.put("fyStartMonth", 4);
		body.put("timezone", "Asia/Kolkata");
		body.put("currency", "inr");
		body.put("signatoryName", "Asha Rao");
		body.put("signatoryDesignation", "Director");
		return body;
	}
}
