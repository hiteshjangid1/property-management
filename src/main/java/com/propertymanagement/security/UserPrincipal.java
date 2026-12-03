package com.propertymanagement.security;

import java.util.Set;
import java.util.UUID;

public record UserPrincipal(
		UUID id,
		String email,
		String fullName,
		Set<String> roles,
		Set<String> permissions,
		Set<UUID> propertyIds,
		boolean mfaEnabled
) {

	public boolean isAdmin() {
		return roles.contains("ADMIN");
	}

	public boolean hasPermission(String permission) {
		return permissions.contains(permission);
	}
}
