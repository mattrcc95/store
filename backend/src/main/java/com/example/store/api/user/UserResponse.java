package com.example.store.api.user;

import java.util.UUID;

import com.example.store.api.organization.OrganizationResponse;

// Never exposes the password (hash). organization is null for the SUPER_ADMIN.
public record UserResponse(
		UUID id,
		String name,
		String surname,
		String username,
		Role role,
		OrganizationResponse organization
) {
}
