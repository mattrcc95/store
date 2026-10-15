package com.example.store.identity.user;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;

// Payload for create. The role is never sent: the SUPER_ADMIN creates ADMINs, an ADMIN creates REGULARs.
// organizationId is required when the SUPER_ADMIN creates an ADMIN and must be absent when an ADMIN
// creates a REGULAR (who always joins the ADMIN's own organization); both checked in UserService.
public record UserCreateRequest(
		@NotBlank String name,
		@NotBlank String surname,
		@NotBlank String username,
		@NotBlank String password,
		UUID organizationId) {
}
