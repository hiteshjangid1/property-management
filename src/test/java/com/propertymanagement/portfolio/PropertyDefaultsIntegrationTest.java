package com.propertymanagement.portfolio;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PropertyDefaultsIntegrationTest extends AbstractIntegrationTest {

	@Test
	void newPropertyGetsSensibleDefaults() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(get("/api/v1/properties/" + propertyId).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.depositMonths").value(2))
				.andExpect(jsonPath("$.dueDay").value(5))
				.andExpect(jsonPath("$.graceDays").value(3))
				.andExpect(jsonPath("$.lateFeeFlat").value(0))
				.andExpect(jsonPath("$.lateFeePct").value(0))
				.andExpect(jsonPath("$.noticeDays").value(30));
	}

	@Test
	void storesLateFeePolicyAndNoticePeriod() throws Exception {
		String admin = loginAdmin();
		Map<String, Object> body = new HashMap<>();
		body.put("name", "Beta Residency");
		body.put("addressLine1", "12 MG Road");
		body.put("city", "Bengaluru");
		body.put("state", "Karnataka");
		body.put("pinCode", "560038");
		body.put("propertyType", "APARTMENT");
		body.put("depositMonths", 3);
		body.put("dueDay", 7);
		body.put("graceDays", 5);
		body.put("lateFeeFlat", 500.25);
		body.put("lateFeePct", 2.5);
		body.put("noticeDays", 45);
		body.put("amenities", "Gym, Covered parking, Power backup");

		mvc.perform(post("/api/v1/properties")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lateFeeFlat").value(500.25))
				.andExpect(jsonPath("$.lateFeePct").value(2.5))
				.andExpect(jsonPath("$.noticeDays").value(45))
				.andExpect(jsonPath("$.amenities").value("Gym, Covered parking, Power backup"));
	}

	@Test
	void rejectsLateFeePercentageAboveHundred() throws Exception {
		String admin = loginAdmin();
		Map<String, Object> body = new HashMap<>();
		body.put("name", "Bad Residency");
		body.put("addressLine1", "12 MG Road");
		body.put("city", "Bengaluru");
		body.put("state", "Karnataka");
		body.put("pinCode", "560038");
		body.put("propertyType", "APARTMENT");
		body.put("lateFeePct", 150);

		mvc.perform(post("/api/v1/properties")
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(body)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}
}
