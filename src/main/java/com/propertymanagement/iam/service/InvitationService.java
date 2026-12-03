package com.propertymanagement.iam.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.common.util.Hashing;
import com.propertymanagement.config.AppProperties;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.Invitation;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.iam.repository.InvitationRepository;
import com.propertymanagement.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

@Service
public class InvitationService {

	private final InvitationRepository invitationRepository;
	private final AppUserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final PasswordPolicy passwordPolicy;
	private final JwtService jwtService;
	private final AuditService auditService;
	private final Duration ttl;
	private final SecureRandom random = new SecureRandom();

	public InvitationService(InvitationRepository invitationRepository, AppUserRepository userRepository,
			PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy, JwtService jwtService,
			AuditService auditService, AppProperties properties) {
		this.invitationRepository = invitationRepository;
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.passwordPolicy = passwordPolicy;
		this.jwtService = jwtService;
		this.auditService = auditService;
		this.ttl = properties.invitations().ttl();
	}

	@Transactional
	public String create(UUID userId, UUID createdBy) {
		invitationRepository.findFirstByUserIdAndAcceptedAtIsNullOrderByCreatedAtDesc(userId)
				.ifPresent(existing -> existing.setAcceptedAt(Instant.now()));

		String rawToken = newToken();
		Invitation invitation = new Invitation(
				userId,
				Hashing.sha256Hex(rawToken),
				Instant.now().plus(ttl),
				createdBy);
		invitationRepository.save(invitation);
		return rawToken;
	}

	@Transactional
	public AuthResult accept(String rawToken, String password, String fullName) {
		Invitation invitation = invitationRepository.findByTokenHash(Hashing.sha256Hex(rawToken))
				.orElseThrow(() -> ApiException.badRequest("INVALID_INVITATION", "Invitation is not valid"));

		if (invitation.getAcceptedAt() != null) {
			throw ApiException.badRequest("INVITATION_USED", "Invitation has already been used");
		}
		if (invitation.getExpiresAt().isBefore(Instant.now())) {
			throw ApiException.badRequest("INVITATION_EXPIRED", "Invitation has expired");
		}

		AppUser user = userRepository.findById(invitation.getUserId())
				.orElseThrow(() -> ApiException.badRequest("INVALID_INVITATION", "Invitation is not valid"));
		if (user.getStatus() == UserStatus.SUSPENDED) {
			throw ApiException.forbidden("ACCOUNT_SUSPENDED", "Account is suspended");
		}

		passwordPolicy.validate(password);
		user.setPasswordHash(passwordEncoder.encode(password));
		user.setStatus(UserStatus.ACTIVE);
		if (fullName != null && !fullName.isBlank()) {
			user.setFullName(fullName.trim());
		}
		invitation.setAcceptedAt(Instant.now());
		userRepository.save(user);

		auditService.recordAs(user.getId(), user.getEmail(), "invitation.accepted", "User", user.getId(),
				Map.of("status", UserStatus.INVITED.name()),
				Map.of("status", UserStatus.ACTIVE.name()));

		return new AuthResult(user, jwtService.issueAccessToken(user.getId()));
	}

	private String newToken() {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}
}
