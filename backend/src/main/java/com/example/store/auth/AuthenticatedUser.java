package com.example.store.auth;

import java.util.UUID;

import com.example.store.user.Role;
import com.example.store.user.User;

// The caller of the current request, as loaded from the database (never from the token's claims).
// Controllers receive it with @AuthenticationPrincipal.
public record AuthenticatedUser(UUID id, String username, Role role, UUID organizationId) {

	public static AuthenticatedUser from(User user) {
		return new AuthenticatedUser(user.getId(), user.getUsername(), user.getRole(), user.getOrganizationId());
	}

}
