package com.example.store.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

// Data-access layer: the only class that talks to the repository, so the service stays persistence-agnostic.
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

	public List<User> findAll() {
		return repository.findAll();
	}

	public boolean existsById(UUID id) {
		return repository.existsById(id);
	}

	public boolean existsByUsername(String username) {
		return repository.existsByUsername(username);
	}

	public void deleteById(UUID id) {
		repository.deleteById(id);
	}

}
