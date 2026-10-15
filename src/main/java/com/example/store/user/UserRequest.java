package com.example.store.user;

import jakarta.validation.constraints.NotNull;

// Payload for create: all fields are mandatory.
public record UserRequest(
		@NotNull String name,
		@NotNull String surname,
		@NotNull String username,
		@NotNull String password) {
}
