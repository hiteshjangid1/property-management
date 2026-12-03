package com.propertymanagement.iam;

import com.propertymanagement.common.util.Hashing;
import com.propertymanagement.iam.repository.InvitationRepository;
import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InvitationIntegrationTest extends AbstractIntegrationTest {

	@Autowired
	private InvitationRepository invitationRepository;

	@Test
	void acceptingInvitationActivatesAccount() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "invitee@example.com", Set.of("LEASING"), Set.of());
		String raw = invitationToken(created);

		mvc.perform(post("/api/v1/invitations/accept")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"token", raw,
								"password", VALID_PASSWORD,
								"fullName", "Invited Person"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.user.status").value("ACTIVE"))
				.andExpect(jsonPath("$.user.fullName").value("Invited Person"));
	}

	@Test
	void invitationCannotBeUsedTwice() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "once@example.com", Set.of("LEASING"), Set.of());
		String raw = invitationToken(created);
		acceptInvitation(raw, VALID_PASSWORD);

		mvc.perform(post("/api/v1/invitations/accept")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"token", raw,
								"password", VALID_PASSWORD))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVITATION_USED"));
	}

	@Test
	void unknownTokenIsRejected() throws Exception {
		mvc.perform(post("/api/v1/invitations/accept")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"token", "not-a-real-token",
								"password", VALID_PASSWORD))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INVITATION"));
	}

	@Test
	void expiredInvitationIsRejected() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "expired@example.com", Set.of("LEASING"), Set.of());
		String raw = invitationToken(created);

		var invitation = invitationRepository.findByTokenHash(Hashing.sha256Hex(raw)).orElseThrow();
		invitation.setExpiresAt(Instant.now().minusSeconds(60));
		invitationRepository.save(invitation);

		mvc.perform(post("/api/v1/invitations/accept")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"token", raw,
								"password", VALID_PASSWORD))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVITATION_EXPIRED"));
	}

	@Test
	void weakPasswordIsRejectedAtAcceptance() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "weak@example.com", Set.of("LEASING"), Set.of());

		mvc.perform(post("/api/v1/invitations/accept")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"token", invitationToken(created),
								"password", "short"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void resendingInvitationInvalidatesPreviousToken() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "resend@example.com", Set.of("LEASING"), Set.of());
		UUID userId = idOf(created);
		String first = invitationToken(created);

		var resent = mvc.perform(post("/api/v1/users/" + userId + "/invitations")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn();
		String second = invitationToken(resent);
		org.assertj.core.api.Assertions.assertThat(second).isNotEqualTo(first);

		mvc.perform(post("/api/v1/invitations/accept")
						.contentType("application/json")
						.content(json.writeValueAsString(Map.of(
								"token", first,
								"password", VALID_PASSWORD))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVITATION_USED"));

		acceptInvitation(second, VALID_PASSWORD);
	}

	@Test
	void invitingAnAlreadyActiveUserIsRejected() throws Exception {
		String admin = loginAdmin();
		var created = createUser(admin, "already@example.com", Set.of("LEASING"), Set.of());
		UUID userId = idOf(created);
		acceptInvitation(invitationToken(created), VALID_PASSWORD);

		mvc.perform(post("/api/v1/users/" + userId + "/invitations")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("USER_ALREADY_ACTIVE"));
	}
}
