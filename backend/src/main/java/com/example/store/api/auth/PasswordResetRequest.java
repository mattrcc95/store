package com.example.store.api.auth;

import jakarta.validation.constraints.NotBlank;

// Sets a new password with the token of a reset link (POST /auth/password-reset, no login needed).
public record PasswordResetRequest(
		@NotBlank String token,
		@NotBlank String password
) {
}
