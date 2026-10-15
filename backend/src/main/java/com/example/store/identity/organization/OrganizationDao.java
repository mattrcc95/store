package com.example.store.identity.organization;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.store.common.ApiException;

// Data-access layer: the only class that talks to the organization repository. get* methods throw a 404.
@Component
public class OrganizationDao {

	private final OrganizationRepository repository;

	public OrganizationDao(OrganizationRepository repository) {
		this.repository = repository;
	}

	public Organization save(Organization organization) {
		return repository.save(organization);
	}

	public Organization getById(UUID id) {
		return repository.findById(id).orElseThrow(() -> ApiException.notFound("Organization", id));
	}

	// Locks the row (SELECT ... FOR UPDATE) until the surrounding transaction ends.
	public Organization getByIdForUpdate(UUID id) {
		return repository.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Organization", id));
	}

	public List<Organization> findAll() {
		return repository.findAllByOrderByNameAsc();
	}

	public boolean existsByName(String name) {
		return repository.existsByName(name);
	}

	public long count() {
		return repository.count();
	}

	public void delete(Organization organization) {
		repository.delete(organization);
	}

}
