package com.example.store.identity.organization;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.api.organization.OrganizationRequest;
import com.example.store.api.organization.OrganizationResponse;

// SUPER_ADMIN only (enforced in SecurityConfig). Organizations can't be deleted through the API: only manually
// in the database, with identity.purge_organization (see the backend README).
@RestController
@RequestMapping("/organizations")
public class OrganizationController {

	private final OrganizationService organizationService;

	public OrganizationController(OrganizationService organizationService) {
		this.organizationService = organizationService;
	}

	@PostMapping
	public ResponseEntity<OrganizationResponse> create(@Valid @RequestBody OrganizationRequest request) {
		OrganizationResponse created = organizationService.create(request);
		return ResponseEntity.created(URI.create("/organizations/" + created.id())).body(created);
	}

	@GetMapping
	public List<OrganizationResponse> findAll() {
		return organizationService.findAll();
	}

	@GetMapping("/{id}")
	public OrganizationResponse findById(@PathVariable UUID id) {
		return organizationService.findById(id);
	}

	@PatchMapping("/{id}")
	public OrganizationResponse rename(@PathVariable UUID id, @Valid @RequestBody OrganizationRequest request) {
		return organizationService.rename(id, request);
	}

}
