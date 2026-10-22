package com.example.store.identity.user;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

// The only class that talks to the reset link repository.
@Component
public class PasswordResetLinkDao {

	private final PasswordResetLinkRepository repository;

	public PasswordResetLinkDao(PasswordResetLinkRepository repository) {
		this.repository = repository;
	}

	public PasswordResetLink save(PasswordResetLink link) {
		return repository.save(link);
	}

	public Optional<PasswordResetLink> findByTokenHash(String tokenHash) {
		return repository.findByTokenHash(tokenHash);
	}

	public void delete(PasswordResetLink link) {
		repository.delete(link);
	}

	// Every link of the user (at most one): replaced by a new link, or void after a password change.
	public void deleteAllOf(UUID userId) {
		repository.deleteByUserId(userId);
	}

}
