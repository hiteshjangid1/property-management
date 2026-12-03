package com.propertymanagement.owner.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.iam.service.InvitationService;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/** Issues and re-issues owner portal invitations without granting a staff role. */
@Service
public class OwnerInvitationService {

	private final OwnerRepository ownerRepository;
	private final AppUserRepository userRepository;
	private final InvitationService invitationService;
	private final AuditService auditService;

	public OwnerInvitationService(OwnerRepository ownerRepository, AppUserRepository userRepository,
			InvitationService invitationService, AuditService auditService) {
		this.ownerRepository = ownerRepository;
		this.userRepository = userRepository;
		this.invitationService = invitationService;
		this.auditService = auditService;
	}

	@Transactional
	public OwnerPortalDtos.InviteResponse invite(UUID ownerId, UserPrincipal principal) {
		Owner owner = ownerRepository.findById(ownerId)
				.orElseThrow(() -> ApiException.notFound("OWNER_NOT_FOUND", "Owner not found"));
		if (owner.getEmail() == null || owner.getEmail().isBlank()) {
			throw ApiException.badRequest("OWNER_EMAIL_REQUIRED",
					"Add an email address to the owner before inviting them");
		}
		String email = owner.getEmail().trim().toLowerCase();

		if (owner.getUserId() != null) {
			AppUser existing = userRepository.findById(owner.getUserId())
					.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Linked user not found"));
			if (existing.getStatus() == UserStatus.INVITED) {
				String token = invitationService.create(existing.getId(), principal.id());
				return new OwnerPortalDtos.InviteResponse(ownerId, existing.getId(), token);
			}
			throw ApiException.conflict("PORTAL_ALREADY_ACTIVE",
					"This owner already has an active portal login");
		}

		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict("EMAIL_IN_USE",
					"A user with this email already exists; link the owner to that account instead");
		}

		AppUser user = AppUser.invited(email, owner.getLegalName(), owner.getPhone());
		userRepository.save(user);
		owner.setUserId(user.getId());
		ownerRepository.save(owner);
		String token = invitationService.create(user.getId(), principal.id());
		auditService.record("owner.invited", "Owner", owner.getId(), null,
				Map.of("userId", user.getId().toString(), "email", email));
		return new OwnerPortalDtos.InviteResponse(ownerId, user.getId(), token);
	}
}
