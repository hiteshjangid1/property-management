package com.propertymanagement.ledger;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpeningBalanceIntegrationTest extends AbstractIntegrationTest {

	private static final String BALANCED = """
			accountCode,debit,credit,description
			1010,150000,,Bank opening balance
			3000,,150000,Retained earnings opening balance
			""";

	private static final String UNBALANCED = """
			accountCode,debit,credit,description
			1010,150000,,Bank opening balance
			9999,,150000,Unknown account
			""";

	@Test
	void previewAndPostABalancedOpeningBalance() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Migration Residency"));
		String base = "/api/v1/properties/" + propertyId + "/opening-balances";

		JsonNode preview = body(mvc.perform(multipart(base + "/preview")
						.file(csv(BALANCED))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(preview.get("totalRows").asInt()).isEqualTo(2);
		assertThat(preview.get("validRows").asInt()).isEqualTo(2);
		assertThat(preview.get("balanced").asBoolean()).isTrue();
		assertThat(preview.get("totalDebit").decimalValue()).isEqualByComparingTo("150000");
		assertThat(preview.get("totalCredit").decimalValue()).isEqualByComparingTo("150000");

		JsonNode posted = body(mvc.perform(multipart(base)
						.file(csv(BALANCED))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andReturn());
		assertThat(posted.get("rowCount").asInt()).isEqualTo(2);
		assertThat(posted.get("journalEntryId").isNull()).isFalse();

		JsonNode history = body(mvc.perform(get("/api/v1/opening-balances")
						.param("propertyId", propertyId.toString())
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(history.size()).isEqualTo(1);
		assertThat(history.get(0).get("propertyId").asText()).isEqualTo(propertyId.toString());
	}

	@Test
	void invalidOpeningBalanceIsRejectedBeforePosting() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Migration Residency"));
		String base = "/api/v1/properties/" + propertyId + "/opening-balances";

		JsonNode preview = body(mvc.perform(multipart(base + "/preview")
						.file(csv(UNBALANCED))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(preview.get("validRows").asInt()).isEqualTo(1);
		assertThat(preview.get("rows").get(1).get("valid").asBoolean()).isFalse();

		mvc.perform(multipart(base)
						.file(csv(UNBALANCED))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("OPENING_BALANCE_INVALID"));
	}

	@Test
	void emptyFileIsRejected() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Migration Residency"));

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/opening-balances/preview")
						.file(csv("accountCode,debit,credit,description\n"))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("OPENING_BALANCE_EMPTY"));
	}

	private MockMultipartFile csv(String content) {
		return new MockMultipartFile("file", "opening-balances.csv", "text/csv",
				content.getBytes(StandardCharsets.UTF_8));
	}

	private JsonNode body(MvcResult result) throws Exception {
		return json.readTree(result.getResponse().getContentAsString());
	}
}
