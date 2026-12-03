package com.propertymanagement.portfolio;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UnitImportIntegrationTest extends AbstractIntegrationTest {

	private static final String HEADER = "label,building,beds,baths,sqft,marketRent,furnishing,status\n";

	@Test
	void previewsCleanFileWithoutWriting() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		createBuilding(admin, propertyId, "Tower A");

		String csv = HEADER
				+ "A-101,Tower A,2,2,1050,25000,SEMI_FURNISHED,VACANT\n"
				+ "A-102,,3,2.5,1400,32000,FURNISHED,VACANT\n";

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import/preview")
						.file(file(csv))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalRows").value(2))
				.andExpect(jsonPath("$.validRows").value(2))
				.andExpect(jsonPath("$.invalidRows").value(0))
				.andExpect(jsonPath("$.rows[0].building").value("Tower A"))
				.andExpect(jsonPath("$.rows[1].furnishing").value("FURNISHED"));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void commitsCleanFile() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID buildingId = idOf(createBuilding(admin, propertyId, "Tower A"));

		String csv = HEADER
				+ "A-101,tower a,2,2,1050,25000,SEMI_FURNISHED,VACANT\n"
				+ "A-102,,3,2.5,1400,32000,FURNISHED,OCCUPIED\n";

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import")
						.file(file(csv))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.validRows").value(2));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(2))
				.andExpect(jsonPath("$.items[0].label").value("A-101"))
				.andExpect(jsonPath("$.items[0].buildingId").value(buildingId.toString()))
				.andExpect(jsonPath("$.items[1].status").value("OCCUPIED"));
	}

	@Test
	void previewReportsRowLevelErrors() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		createUnit(admin, propertyId, "A-100");

		String csv = HEADER
				+ ",Tower A,2,2,1000,25000,,VACANT\n"
				+ "A-101,Ghost Tower,2,2,1000,25000,,VACANT\n"
				+ "A-102,,2,2,1000,not-a-number,,VACANT\n"
				+ "a-100,,2,2,1000,25000,,VACANT\n";

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import/preview")
						.file(file(csv))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalRows").value(4))
				.andExpect(jsonPath("$.validRows").value(0))
				.andExpect(jsonPath("$.invalidRows").value(4))
				.andExpect(jsonPath("$.rows[0].errors[0]").value("Label is required"))
				.andExpect(jsonPath("$.rows[1].errors[0]").value("Unknown building: Ghost Tower"))
				.andExpect(jsonPath("$.rows[2].errors[0]").value("Market rent must be a number"))
				.andExpect(jsonPath("$.rows[3].errors[0]").value("Label already exists for this property"));
	}

	@Test
	void commitRejectsFileWithErrorsAndWritesNothing() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		String csv = HEADER
				+ "A-101,,2,2,1000,25000,,VACANT\n"
				+ ",,2,2,1000,25000,,VACANT\n";

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import")
						.file(file(csv))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNIT_IMPORT_INVALID"))
				.andExpect(jsonPath("$.rows.length()").value(2))
				.andExpect(jsonPath("$.rows[1].valid").value(false));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/units")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void rejectsDuplicateLabelsInsideFileOnCommit() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		String csv = HEADER
				+ "A-101,,2,2,1000,25000,,VACANT\n"
				+ "a-101,,2,2,1000,25000,,VACANT\n";

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import")
						.file(file(csv))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNIT_IMPORT_INVALID"))
				.andExpect(jsonPath("$.rows[1].errors[0]").value("Duplicate label in this file"));
	}

	@Test
	void rejectsMissingMarketRentColumnValues() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		String csv = HEADER + "A-101,,2,2,1000,,,VACANT\n";

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import/preview")
						.file(file(csv))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.invalidRows").value(1))
				.andExpect(jsonPath("$.rows[0].errors[0]").value("Market rent is required"));
	}

	@Test
	void rejectsEmptyFile() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import/preview")
						.file(file(HEADER))
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNIT_IMPORT_EMPTY"));
	}

	@Test
	void scopedManagerCannotImportIntoAnotherProperty() throws Exception {
		String admin = loginAdmin();
		UUID ownProperty = idOf(createProperty(admin, "Alpha Residency"));
		UUID otherProperty = idOf(createProperty(admin, "Beta Residency"));

		var created = createUser(admin, "import.manager@example.com", Set.of("MANAGER"),
				Set.of(ownProperty));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(multipart("/api/v1/properties/" + otherProperty + "/units/import")
						.file(file(HEADER + "B-101,,2,2,1000,25000,,VACANT\n"))
						.header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());
	}

	@Test
	void technicianCannotImport() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		var created = createUser(admin, "import.tech@example.com", Set.of("TECHNICIAN"),
				Set.of(propertyId));
		String technician = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/units/import")
						.file(file(HEADER + "A-101,,2,2,1000,25000,,VACANT\n"))
						.header("Authorization", bearer(technician)))
				.andExpect(status().isForbidden());
	}

	private MockMultipartFile file(String csv) {
		return new MockMultipartFile("file", "units.csv", "text/csv",
				csv.getBytes(StandardCharsets.UTF_8));
	}
}
