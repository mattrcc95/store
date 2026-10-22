package com.example.store.api.user;

import java.time.Instant;

// The secret of a new reset link, shown once: the client builds the link from it (#/reset-password/<token>)
// and the manager hands it to the user. Valid until expiresAt, for one use.
public record PasswordResetLinkResponse(
		String token,
		Instant expiresAt
) {
}
