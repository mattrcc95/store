package com.example.store.identity.auth;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// store.jwt.*: the HMAC secret comes from the STORE_JWT_SECRET env var (or the git-ignored local properties).
// Validated at startup: a missing or short secret stops the application.
@Validated
@ConfigurationProperties("store.jwt")
public record JwtProperties(
		// HS256 needs a key of at least 256 bits, e.g. the output of: openssl rand -base64 48
		@NotBlank @Size(min = 32, message = "must be at least 32 characters (env STORE_JWT_SECRET)") String secret,
		@NotNull Duration ttl,
		@NotBlank String issuer
) {
}
