package com.example.store.identity.user;

import java.util.UUID;

import com.example.store.identity.organization.OrganizationResponse;

// Never exposes the password (hash). organization is null for the SUPER_ADMIN.
public record UserResponse(UUID id, String name, String surname, String username, Role role,
		OrganizationResponse organization) {

	// Reads the lazy organization: call inside a transaction (or with the organization fetched).
	static UserResponse from(User user) {
		return new UserResponse(user.getId(), user.getName(), user.getSurname(), user.getUsername(), user.getRole(),
				user.getOrganization() == null ? null : OrganizationResponse.from(user.getOrganization()));
	}

}
