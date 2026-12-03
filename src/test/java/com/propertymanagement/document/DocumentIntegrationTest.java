package com.propertymanagement.document;

import com.propertymanagement.common.util.Hashing;
import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentIntegrationTest extends AbstractIntegrationTest {

	private static final byte[] PDF_BYTES = "%PDF-1.7 test ownership proof".getBytes(StandardCharsets.UTF_8);

	@Test
	void uploadsListsDownloadsAndDeletes() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		UUID documentId = idOf(mvc.perform(multipart("/api/v1/properties/" + propertyId + "/documents")
						.file(file("ownership proof.pdf", "application/pdf", PDF_BYTES))
						.param("classification", "OWNERSHIP_PROOF")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.classification").value("OWNERSHIP_PROOF"))
				.andExpect(jsonPath("$.fileName").value("ownership proof.pdf"))
				.andExpect(jsonPath("$.mimeType").value("application/pdf"))
				.andExpect(jsonPath("$.sizeBytes").value(PDF_BYTES.length))
				.andExpect(jsonPath("$.checksum").value(Hashing.sha256Hex(PDF_BYTES)))
				.andReturn());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/documents")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(documentId.toString()));

		MvcResult download = mvc.perform(get("/api/v1/properties/" + propertyId + "/documents/"
						+ documentId + "/download")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/pdf"))
				.andExpect(header().string("Content-Disposition",
						org.hamcrest.Matchers.containsString("ownership")))
				.andReturn();
		assertThat(download.getResponse().getContentAsByteArray()).isEqualTo(PDF_BYTES);

		mvc.perform(delete("/api/v1/properties/" + propertyId + "/documents/" + documentId)
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/documents")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mvc.perform(get("/api/v1/properties/" + propertyId + "/documents/" + documentId + "/download")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
	}

	@Test
	void rejectsUnsupportedMimeType() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/documents")
						.file(file("notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8)))
						.param("classification", "OTHER")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_DOCUMENT_TYPE"));
	}

	@Test
	void rejectsUnknownClassification() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/documents")
						.file(file("proof.pdf", "application/pdf", PDF_BYTES))
						.param("classification", "NOT_A_THING")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_CLASSIFICATION"));
	}

	@Test
	void rejectsEmptyFile() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/documents")
						.file(file("empty.pdf", "application/pdf", new byte[0]))
						.param("classification", "OTHER")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("DOCUMENT_EMPTY"));
	}

	@Test
	void rejectsOversizedFile() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		byte[] tooLarge = new byte[1024 * 1024 + 1];

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/documents")
						.file(file("big.pdf", "application/pdf", tooLarge))
						.param("classification", "OTHER")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("DOCUMENT_TOO_LARGE"));
	}

	@Test
	void scopedManagerCannotSeeAnotherPropertysDocuments() throws Exception {
		String admin = loginAdmin();
		UUID ownProperty = idOf(createProperty(admin, "Alpha Residency"));
		UUID otherProperty = idOf(createProperty(admin, "Beta Residency"));

		var created = createUser(admin, "doc.manager@example.com", Set.of("MANAGER"),
				Set.of(ownProperty));
		String manager = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties/" + otherProperty + "/documents")
						.header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());

		mvc.perform(multipart("/api/v1/properties/" + otherProperty + "/documents")
						.file(file("proof.pdf", "application/pdf", PDF_BYTES))
						.param("classification", "OTHER")
						.header("Authorization", bearer(manager)))
				.andExpect(status().isNotFound());
	}

	@Test
	void technicianCanListButNotUpload() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));

		var created = createUser(admin, "doc.tech@example.com", Set.of("TECHNICIAN"),
				Set.of(propertyId));
		String technician = acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(get("/api/v1/properties/" + propertyId + "/documents")
						.header("Authorization", bearer(technician)))
				.andExpect(status().isOk());

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/documents")
						.file(file("proof.pdf", "application/pdf", PDF_BYTES))
						.param("classification", "OTHER")
						.header("Authorization", bearer(technician)))
				.andExpect(status().isForbidden());
	}

	private MockMultipartFile file(String name, String contentType, byte[] content) {
		return new MockMultipartFile("file", name, contentType, content);
	}
}
