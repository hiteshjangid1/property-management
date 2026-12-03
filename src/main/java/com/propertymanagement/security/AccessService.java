package com.propertymanagement.security;

import com.propertymanagement.common.error.ApiException;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
public class AccessService {

	public void requireAdmin(UserPrincipal principal) {
		if (!principal.isAdmin()) {
			throw ApiException.forbidden("FORBIDDEN", "Administrator role required");
		}
	}

	/**
	 * Returns 404 rather than 403 for out-of-scope properties so the API does not confirm
	 * that an unassigned resource exists.
	 */
	public void requireProperty(UserPrincipal principal, UUID propertyId) {
		if (principal.isAdmin()) {
			return;
		}
		if (!principal.propertyIds().contains(propertyId)) {
			throw ApiException.notFound("PROPERTY_NOT_FOUND", "Property not found");
		}
	}

	public boolean canSeeProperty(UserPrincipal principal, UUID propertyId) {
		return principal.isAdmin() || principal.propertyIds().contains(propertyId);
	}

	public Set<UUID> assignedPropertyIds(UserPrincipal principal) {
		return principal.propertyIds();
	}
}
