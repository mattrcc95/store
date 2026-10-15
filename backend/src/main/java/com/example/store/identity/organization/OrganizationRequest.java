package com.example.store.identity.organization;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Payload for create and rename.
public record OrganizationRequest(
		@NotBlank @Size(max = 100, message = "it must not exceed 100 characters") String name) {
}
