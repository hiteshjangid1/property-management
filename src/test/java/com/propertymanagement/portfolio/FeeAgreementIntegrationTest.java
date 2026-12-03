package com.propertymanagement.portfolio;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FeeAgreementIntegrationTest extends AbstractIntegrationTest {

	@Test
	void createsListsAndActivatesAgreement() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Owner One"));

		UUID agreementId = idOf(mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(ownerId, "PERCENT_OF_COLLECTION", "8"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.rate").value(8))
				.andExpect(jsonPath("$.gstRate").value(18))
				.andExpect(jsonPath("$.effectiveFrom").isNotEmpty())
				.andReturn());

		mvc.perform(get(feeUrl(propertyId)).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		mvc.perform(get(feeUrl(propertyId) + "/active").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(agreementId.toString()));
	}

	@Test
	void updatesAndDeletesAgreement() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID agreementId = idOf(mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(null, "FLAT_MONTHLY", "5000"))))
				.andExpect(status().isCreated())
				.andReturn());

		mvc.perform(put(feeUrl(propertyId) + "/" + agreementId)
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(null, "FLAT_MONTHLY", "6500"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rate").value(6500));

		mvc.perform(delete(feeUrl(propertyId) + "/" + agreementId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNoContent());

		mvc.perform(get(feeUrl(propertyId)).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void rejectsOverlappingAgreementOfSameTypeAndOwner() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Owner One"));

		mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(ownerId, "PERCENT_OF_COLLECTION", "8"))))
				.andExpect(status().isCreated());

		mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(ownerId, "PERCENT_OF_COLLECTION", "9"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("FEE_AGREEMENT_OVERLAP"));
	}

	@Test
	void allowsDifferentFeeTypesOverTheSamePeriod() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID ownerId = idOf(createOwner(admin, "Owner One"));

		mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(ownerId, "PERCENT_OF_COLLECTION", "8"))))
				.andExpect(status().isCreated());

		mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(ownerId, "FLAT_MONTHLY", "5000"))))
				.andExpect(status().isCreated());
	}

	@Test
	void rejectsPercentageAboveHundred() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(null, "PERCENT_OF_COLLECTION", "101"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_FEE_RATE"));
	}

	@Test
	void rejectsUnknownOwner() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(admin))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(UUID.randomUUID(), "FLAT_MONTHLY", "5000"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_OWNER"));
	}

	@Test
	void accountantCanReadButNotWrite() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		var created = createUser(admin, "fee.accountant@example.com", Set.of("ACCOUNTANT"), Set.of(propertyId));
		String accountant = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get(feeUrl(propertyId)).header("Authorization", bearer(accountant)))
				.andExpect(status().isOk());

		mvc.perform(post(feeUrl(propertyId))
						.header("Authorization", bearer(accountant))
						.contentType("application/json")
						.content(json.writeValueAsString(feeBody(null, "FLAT_MONTHLY", "5000"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void leasingCannotReadFeeAgreements() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		var created = createUser(admin, "fee.leasing@example.com", Set.of("LEASING"), Set.of(propertyId));
		String leasing = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get(feeUrl(propertyId)).header("Authorization", bearer(leasing)))
				.andExpect(status().isForbidden());
	}

	@Test
	void scopedManagerCannotSeeAnotherPropertysFees() throws Exception {
		String admin = loginAdmin();
		UUID ownProperty = idOf(createProperty(admin, "Alpha Residency"));
		UUID otherProperty = idOf(createProperty(admin, "Beta Residency"));

		var created = createUser(admin, "fee.manager@example.com", Set.of("MANAGER"), Set.of(ownProperty));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get(feeUrl(otherProperty)).header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());
	}

	private String feeUrl(UUID propertyId) {
		return "/api/v1/properties/" + propertyId + "/fee-agreements";
	}

	private Map<String, Object> feeBody(UUID ownerId, String feeType, String rate) {
		Map<String, Object> body = new HashMap<>();
		if (ownerId != null) {
			body.put("ownerId", ownerId);
		}
		body.put("feeType", feeType);
		body.put("rate", new BigDecimal(rate));
		body.put("effectiveFrom", LocalDate.now().minusMonths(1).toString());
		return body;
	}
}
