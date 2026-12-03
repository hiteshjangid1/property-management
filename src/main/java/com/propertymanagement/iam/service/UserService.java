package com.propertymanagement.iam.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.Role;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.iam.repository.RoleRepository;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserService {

	private final AppUserRepository userRepository;
	private final RoleRepository roleRepository;
	private final PropertyRepository propertyRepository;
	private final InvitationService invitationService;
	private final AuditService auditService;

	public UserService(AppUserRepository userRepository, RoleRepository roleRepository,
			PropertyRepository propertyRepository, InvitationService invitationService,
			AuditService auditService) {
		this.userRepository = userRepository;
		this.roleRepository = roleRepository;
		this.propertyRepository = propertyRepository;
		this.invitationService = invitationService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public Page<AppUser> list(Pageable pageable) {
		return userRepository.findAll(pageable);
	}

	@Transactional(readOnly = true)
	public AppUser require(UUID id) {
		return userRepository.findById(id)
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found"));
	}

	@Transactional
	public CreatedUser create(CreateUserCommand command, UserPrincipal actor) {
		String email = command.email().trim().toLowerCase();
		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict("EMAIL_IN_USE", "A user with this email already exists");
		}
		Set<Role> roles = resolveRoles(command.roleCodes());
		Set<UUID> propertyIds = resolveProperties(command.propertyIds());

		AppUser user = AppUser.invited(email, command.fullName().trim(), command.phone());
		user.setRoles(roles);
		user.setPropertyIds(new LinkedHashSet<>(propertyIds));
		userRepository.save(user);

		String token = invitationService.create(user.getId(), actor.id());
		auditService.recordAs(actor.id(), actor.email(), "user.created", "User", user.getId(),
				null, snapshot(user));
		return new CreatedUser(user, token);
	}

	@Transactional
	public AppUser updateAccess(UUID id, UpdateAccessCommand command, UserPrincipal actor) {
		AppUser user = require(id);
		Set<Role> roles = resolveRoles(command.roleCodes());
		Set<UUID> propertyIds = resolveProperties(command.propertyIds());

		boolean losesAdmin = user.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getCode()))
				&& roles.stream().noneMatch(r -> "ADMIN".equals(r.getCode()));
		if (losesAdmin) {
			ensureAnotherActiveAdmin(user);
		}

		Map<String, Object> before = snapshot(user);
		user.setRoles(roles);
		user.setPropertyIds(new LinkedHashSet<>(propertyIds));
		userRepository.save(user);
		auditService.recordAs(actor.id(), actor.email(), "user.access_changed", "User", user.getId(),
				before, snapshot(user));
		return user;
	}

	@Transactional
	public AppUser suspend(UUID id, UUID handoverToUserId, UserPrincipal actor) {
		AppUser user = require(id);
		if (user.getId().equals(actor.id())) {
			throw ApiException.conflict("CANNOT_SUSPEND_SELF", "You cannot suspend your own account");
		}
		if (user.getStatus() == UserStatus.SUSPENDED) {
			return user;
		}
		ensureAnotherActiveAdmin(user);
		Map<String, Object> before = snapshot(user);

		if (!user.getPropertyIds().isEmpty()) {
			AppUser handover = resolveHandover(user, handoverToUserId);
			List<String> oldScope = user.getPropertyIds().stream().map(UUID::toString).sorted().toList();
			Map<String, Object> handoverBefore = snapshot(handover);
			handover.getPropertyIds().addAll(user.getPropertyIds());
			user.setPropertyIds(new LinkedHashSet<>());
			userRepository.save(handover);
			auditService.recordAs(actor.id(), actor.email(), "user.scope_transferred", "User", user.getId(),
					Map.of("propertyIds", oldScope),
					Map.of("propertyIds", List.of(), "handoverToUserId", handover.getId().toString()));
			auditService.recordAs(actor.id(), actor.email(), "user.scope_received", "User", handover.getId(),
					handoverBefore, snapshot(handover));
		}

		user.setStatus(UserStatus.SUSPENDED);
		userRepository.save(user);
		auditService.recordAs(actor.id(), actor.email(), "user.suspended", "User", user.getId(),
				before, snapshot(user));
		return user;
	}

	private AppUser resolveHandover(AppUser suspended, UUID handoverToUserId) {
		if (handoverToUserId == null) {
			throw ApiException.badRequest("HANDOVER_REQUIRED",
					"This user manages properties; choose who takes over their portfolio");
		}
		if (handoverToUserId.equals(suspended.getId())) {
			throw ApiException.badRequest("INVALID_HANDOVER_USER",
					"Choose a different user to take over the property scope");
		}
		AppUser handover = userRepository.findById(handoverToUserId)
				.orElseThrow(() -> ApiException.badRequest("INVALID_HANDOVER_USER",
						"The handover user does not exist"));
		if (handover.getStatus() != UserStatus.ACTIVE) {
			throw ApiException.badRequest("HANDOVER_USER_INACTIVE",
					"The handover user must have an active account");
		}
		return handover;
	}

	@Transactional
	public AppUser activate(UUID id, UserPrincipal actor) {
		AppUser user = require(id);
		if (user.getStatus() == UserStatus.INVITED) {
			throw ApiException.conflict("USE_INVITATION", "Invited users must accept their invitation");
		}
		Map<String, Object> before = snapshot(user);
		user.setStatus(UserStatus.ACTIVE);
		userRepository.save(user);
		auditService.recordAs(actor.id(), actor.email(), "user.activated", "User", user.getId(),
				before, snapshot(user));
		return user;
	}

	@Transactional
	public String resendInvitation(UUID id, UserPrincipal actor) {
		AppUser user = require(id);
		if (user.getStatus() != UserStatus.INVITED) {
			throw ApiException.conflict("USER_ALREADY_ACTIVE", "Only invited users can be re-invited");
		}
		String token = invitationService.create(user.getId(), actor.id());
		auditService.recordAs(actor.id(), actor.email(), "invitation.resent", "User", user.getId(), null, null);
		return token;
	}

	@Transactional
	public AppUser resetMfa(UUID id, UserPrincipal actor) {
		AppUser user = require(id);
		Map<String, Object> before = Map.of("mfaEnabled", user.isMfaEnabled());
		user.setMfaEnabled(false);
		user.setMfaSecret(null);
		userRepository.save(user);
		auditService.recordAs(actor.id(), actor.email(), "user.mfa_reset", "User", user.getId(),
				before, Map.of("mfaEnabled", false));
		return user;
	}

	private void ensureAnotherActiveAdmin(AppUser target) {
		boolean isActiveAdmin = target.getStatus() == UserStatus.ACTIVE
				&& target.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getCode()));
		if (!isActiveAdmin) {
			return;
		}
		long admins = userRepository.countByRoles_CodeAndStatus("ADMIN", UserStatus.ACTIVE);
		if (admins <= 1) {
			throw ApiException.conflict("LAST_ADMIN", "At least one active administrator must remain");
		}
	}

	private Set<Role> resolveRoles(Set<String> roleCodes) {
		if (roleCodes == null || roleCodes.isEmpty()) {
			throw ApiException.badRequest("ROLE_REQUIRED", "At least one role is required");
		}
		Set<String> codes = roleCodes.stream()
				.map(code -> code.trim().toUpperCase())
				.collect(Collectors.toCollection(LinkedHashSet::new));
		List<Role> roles = roleRepository.findAllByCodeIn(codes);
		if (roles.size() != codes.size()) {
			Set<String> found = roles.stream().map(Role::getCode).collect(Collectors.toSet());
			List<String> missing = codes.stream().filter(code -> !found.contains(code)).toList();
			throw ApiException.badRequest("INVALID_ROLE", "Unknown role(s): " + String.join(", ", missing));
		}
		return new LinkedHashSet<>(roles);
	}

	private Set<UUID> resolveProperties(Set<UUID> propertyIds) {
		if (propertyIds == null || propertyIds.isEmpty()) {
			return Set.of();
		}
		Set<UUID> ids = new LinkedHashSet<>(propertyIds);
		if (propertyRepository.findAllById(ids).size() != ids.size()) {
			throw ApiException.badRequest("INVALID_PROPERTY", "One or more properties do not exist");
		}
		return ids;
	}

	private Map<String, Object> snapshot(AppUser user) {
		return AuditService.snapshot(
				"email", user.getEmail(),
				"status", user.getStatus().name(),
				"roles", user.getRoles().stream().map(Role::getCode).sorted().toList(),
				"propertyIds", user.getPropertyIds().stream().map(UUID::toString).sorted().toList());
	}

	public record CreateUserCommand(String email, String fullName, String phone,
			Set<String> roleCodes, Set<UUID> propertyIds) {
	}

	public record UpdateAccessCommand(Set<String> roleCodes, Set<UUID> propertyIds) {
	}

	public record CreatedUser(AppUser user, String invitationToken) {
	}
}
