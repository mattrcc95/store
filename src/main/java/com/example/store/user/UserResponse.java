package com.example.store.user;

import java.util.UUID;

// Never exposes the password (hash).
public record UserResponse(UUID id, String name, String surname, String username) {

	static UserResponse from(User user) {
		return new UserResponse(user.getId(), user.getName(), user.getSurname(), user.getUsername());
	}

}
