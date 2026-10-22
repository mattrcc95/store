package com.example.store.identity.auth;

import java.util.UUID;

import com.example.store.api.user.Role;
import com.example.store.identity.user.User;

// The caller of the current request, as loaded from the database (never from the token's claims).
// Controllers receive it with @AuthenticationPrincipal.
public record AuthenticatedUser(
		UUID id,
		String username,
		Role role,
		UUID organizationId,
		String name,
		String surname
) {

	public static AuthenticatedUser from(User user) {
		return new AuthenticatedUser(user.getId(), user.getUsername(), user.getRole(), user.getOrganizationId(),
				user.getName(), user.getSurname());
	}

	// "name surname", e.g. as the seller of a sale.
	public String fullName() {
		return name + " " + surname;
	}

}
