package com.example.store.identity.user;

import com.example.store.api.user.UserResponse;
import com.example.store.identity.organization.OrganizationMapper;

// Entity → api DTO.
final class UserMapper {

	private UserMapper() {
	}

	// Reads the lazy organization: call inside a transaction (or with the organization fetched).
	static UserResponse toResponse(User user) {
		return new UserResponse(
				user.getId(),
				user.getName(),
				user.getSurname(),
				user.getUsername(),
				user.getRole(),
				user.getOrganization() == null ? null : OrganizationMapper.toResponse(user.getOrganization())
		);
	}

}
