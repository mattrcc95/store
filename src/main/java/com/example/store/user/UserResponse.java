package com.example.store.user;

import java.util.UUID;

public record UserResponse(UUID id, String name, String surname) {

	static UserResponse from(User user) {
		return new UserResponse(user.getId(), user.getName(), user.getSurname());
	}

}
