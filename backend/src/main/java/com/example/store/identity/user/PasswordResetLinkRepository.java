package com.example.store.identity.user;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface PasswordResetLinkRepository extends Repository<PasswordResetLink, UUID> {

	PasswordResetLink save(PasswordResetLink link);

	Optional<PasswordResetLink> findByTokenHash(String tokenHash);

	void delete(PasswordResetLink link);

	// A bulk delete runs right away (unlike an entity removal, flushed after inserts), so a user's old link is
	// gone before the new one is inserted under the same unique user_id.
	@Modifying(flushAutomatically = true)
	@Query("delete from PasswordResetLink link where link.user.id = :userId")
	int deleteByUserId(UUID userId);

}
