package com.propertymanagement.iam.web.dto;

import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class UserDtos {

	private UserDtos() {
	}

	public record UserResponse(UUID id, String email, String fullName, String phone, String status,
			boolean mfaEnabled, Set<String> roles, Set<UUID> propertyIds, Instant createdAt,
			Instant lastLoginAt) {

		public static UserResponse from(AppUser user) {
			return new UserResponse(
					user.getId(),
					user.getEmail(),
					user.getFullName(),
					user.getPhone(),
					user.getStatus().name(),
					user.isMfaEnabled(),
					user.getRoles().stream().map(Role::getCode).collect(Collectors.toCollection(java.util.LinkedHashSet::new)),
					Set.copyOf(user.getPropertyIds()),
					user.getCreatedAt(),
					user.getLastLoginAt());
		}
	}

	public record CreateUserRequest(
			@NotBlank @Email @Size(max = 255) String email,
			@NotBlank @Size(max = 255) String fullName,
			@Size(max = 20) String phone,
			@NotEmpty Set<@NotBlank String> roleCodes,
			Set<UUID> propertyIds) {
	}

	public record CreateUserResponse(UserResponse user, String invitationToken) {
	}

	public record UpdateAccessRequest(
			@NotEmpty Set<@NotBlank String> roleCodes,
			Set<UUID> propertyIds) {
	}

	public record SuspendUserRequest(UUID handoverToUserId) {
	}

	public record RoleResponse(UUID id, String code, String name, Set<String> permissions) {

		public static RoleResponse from(Role role) {
			return new RoleResponse(role.getId(), role.getCode(), role.getName(), Set.copyOf(role.getPermissions()));
		}
	}

	public record InvitationResponse(String invitationToken) {
	}
}
