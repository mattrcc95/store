package com.example.store.identity.organization;

import com.example.store.api.organization.OrganizationResponse;

// Entity → api DTO. Public because users embed their organization (UserMapper).
public final class OrganizationMapper {

	private OrganizationMapper() {
	}

	public static OrganizationResponse toResponse(Organization organization) {
		return new OrganizationResponse(organization.getId(), organization.getName());
	}

}
