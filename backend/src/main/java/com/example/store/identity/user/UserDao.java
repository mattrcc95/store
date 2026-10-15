package com.example.store.identity.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.store.common.ApiException;

// Data-access layer: the only class that talks to the user repository, so services stay persistence-agnostic.
// get* methods throw a 404, find* methods return Optional. Username lookups are case-insensitive.
@Component
public class UserDao {

	private final UserRepository repository;

	public UserDao(UserRepository repository) {
		this.repository = repository;
	}

	public User save(User user) {
		return repository.save(user);
	}

	public Optional<User> findById(UUID id) {
		return repository.findById(id);
	}

	public User getById(UUID id) {
		return findById(id).orElseThrow(() -> ApiException.notFound("User", id));
	}

	public Optional<User> findByUsername(String username) {
		return repository.findByUsername(User.normalizeUsername(username));
	}

	public Optional<User> findSuperAdmin() {
		return repository.findByRole(Role.SUPER_ADMIN);
	}

	public List<User> findAll() {
		return repository.findAllByOrderByUsernameAsc();
	}

	public List<User> findAllByOrganization(UUID organizationId) {
		return repository.findAllByOrganization_IdOrderByUsernameAsc(organizationId);
	}

	public List<User> findAllByOrganizationAndRole(UUID organizationId, Role role) {
		return repository.findAllByOrganization_IdAndRoleOrderByUsernameAsc(organizationId, role);
	}

	public long countByOrganizationAndRole(UUID organizationId, Role role) {
		return repository.countByOrganization_IdAndRole(organizationId, role);
	}

	public boolean existsByUsername(String username) {
		return repository.existsByUsername(User.normalizeUsername(username));
	}

	public void delete(User user) {
		repository.delete(user);
	}

	public void deleteAllByOrganizationId(UUID organizationId) {
		repository.deleteAllByOrganizationId(organizationId);
	}

}
