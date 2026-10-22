package com.example.store.api.auth;

// tokenType is always "Bearer"; expiresIn is in seconds, as in OAuth2 token responses.
public record TokenResponse(
		String accessToken,
		String tokenType,
		long expiresIn
) {
}
