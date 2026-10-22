package com.example.store.api.organization;

import java.util.UUID;

public record OrganizationResponse(
		UUID id,
		String name
) {
}
