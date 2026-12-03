package com.propertymanagement.lease;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LeaseDocumentIntegrationTest extends AbstractIntegrationTest {

	private static final byte[] PDF_BYTES = "%PDF-1.7 executed agreement".getBytes(StandardCharsets.UTF_8);

	@Test
	void executedAgreementIsVersionedPerLease() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		String path = "/api/v1/properties/" + propertyId + "/leases/" + leaseId + "/documents";

		mvc.perform(multipart(path)
						.file(file("agreement.pdf"))
						.param("classification", "EXECUTED_AGREEMENT")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.classification").value("EXECUTED_AGREEMENT"))
				.andExpect(jsonPath("$.version").value(1));

		mvc.perform(multipart(path)
						.file(file("agreement-signed.pdf"))
						.param("classification", "EXECUTED_AGREEMENT")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.version").value(2));

		mvc.perform(get(path).header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[?(@.version == 2)]").exists());
	}

	@Test
	void tenantCanListAndDownloadTheLeaseAgreement() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID ownerId = idOf(createOwner(admin, "Asha Rao"));
		createOwnership(admin, propertyId, ownerId, "100");
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));
		UUID partyId = idOf(addPrimaryTenant(admin, propertyId, leaseId,
				"document.tenant@example.com", true));
		activateLease(admin, propertyId, leaseId);

		UUID documentId = idOf(mvc.perform(multipart("/api/v1/properties/" + propertyId
						+ "/leases/" + leaseId + "/documents")
						.file(file("unsigned.pdf"))
						.param("classification", "EXECUTED_AGREEMENT")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andReturn());

		MvcResult invite = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
						.post("/api/v1/properties/" + propertyId + "/leases/" + leaseId
								+ "/parties/" + partyId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		String tenant = acceptInvitation(invitationToken(invite), VALID_PASSWORD);

		mvc.perform(get("/api/v1/portal/leases/" + leaseId + "/documents")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].fileName").value("unsigned.pdf"))
				.andExpect(jsonPath("$[0].version").value(1));

		MvcResult download = mvc.perform(get("/api/v1/portal/leases/" + leaseId
						+ "/documents/" + documentId + "/download")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(download.getResponse().getContentAsByteArray()).isEqualTo(PDF_BYTES);
	}

	@Test
	void anotherTenantCannotReadTheDocuments() throws Exception {
		String admin = loginAdmin();
		UUID propertyA = idOf(createProperty(admin, "Alpha Residency"));
		UUID propertyB = idOf(createProperty(admin, "Beta Residency"));
		UUID unitA = idOf(createUnit(admin, propertyA, "A-101"));
		UUID unitB = idOf(createUnit(admin, propertyB, "B-101"));

		UUID ownerA = idOf(createOwner(admin, "Asha Rao"));
		UUID ownerB = idOf(createOwner(admin, "Bala Rao"));
		createOwnership(admin, propertyA, ownerA, "100");
		createOwnership(admin, propertyB, ownerB, "100");
		UUID leaseA = idOf(createLease(admin, propertyA, unitA));
		UUID leaseB = idOf(createLease(admin, propertyB, unitB));
		UUID partyA = idOf(addPrimaryTenant(admin, propertyA, leaseA, "tenant.a@example.com", true));
		addPrimaryTenant(admin, propertyB, leaseB, "tenant.b@example.com", true);
		activateLease(admin, propertyA, leaseA);
		activateLease(admin, propertyB, leaseB);

		MvcResult invite = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
						.post("/api/v1/properties/" + propertyA + "/leases/" + leaseA
								+ "/parties/" + partyA + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		String tenantA = acceptInvitation(invitationToken(invite), VALID_PASSWORD);

		mvc.perform(get("/api/v1/portal/leases/" + leaseB + "/documents")
						.header("Authorization", bearer(tenantA)))
				.andExpect(status().isNotFound());
	}

	@Test
	void tenantCannotUploadLeaseDocuments() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitId = idOf(createUnit(admin, propertyId, "A-101"));
		UUID leaseId = idOf(createLease(admin, propertyId, unitId));

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/leases/" + leaseId
						+ "/documents")
						.file(file("agreement.pdf"))
						.param("classification", "EXECUTED_AGREEMENT")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated());

		UUID partyId = idOf(addPrimaryTenant(admin, propertyId, leaseId,
				"upload.tenant@example.com", true));
		MvcResult invite = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
						.post("/api/v1/properties/" + propertyId + "/leases/" + leaseId
								+ "/parties/" + partyId + "/invite")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		String tenant = acceptInvitation(invitationToken(invite), VALID_PASSWORD);

		mvc.perform(multipart("/api/v1/properties/" + propertyId + "/leases/" + leaseId
						+ "/documents")
						.file(file("tenant-upload.pdf"))
						.param("classification", "EXECUTED_AGREEMENT")
						.header("Authorization", bearer(tenant)))
				.andExpect(status().isForbidden());
	}

	@Test
	void documentLookupIsScopedToTheLease() throws Exception {
		String admin = loginAdmin();
		UUID propertyId = idOf(createProperty(admin, "Alpha Residency"));
		UUID unitA = idOf(createUnit(admin, propertyId, "A-101"));
		UUID unitB = idOf(createUnit(admin, propertyId, "A-102"));
		UUID leaseA = idOf(createLease(admin, propertyId, unitA));
		UUID leaseB = idOf(createLease(admin, propertyId, unitB));

		UUID documentId = idOf(mvc.perform(multipart("/api/v1/properties/" + propertyId
						+ "/leases/" + leaseA + "/documents")
						.file(file("agreement.pdf"))
						.param("classification", "EXECUTED_AGREEMENT")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isCreated())
				.andReturn());

		mvc.perform(get("/api/v1/properties/" + propertyId + "/leases/" + leaseB
						+ "/documents/" + documentId + "/download")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isNotFound());
	}

	private MockMultipartFile file(String name) {
		return new MockMultipartFile("file", name, "application/pdf", PDF_BYTES);
	}
}
