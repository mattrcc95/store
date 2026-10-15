package com.example.store.identity.organization;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

	boolean existsByName(String name);

	List<Organization> findAllByOrderByNameAsc();

	// SELECT ... FOR UPDATE: serializes operations that must see a stable set of members (e.g. "is this the last admin?").
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from Organization o where o.id = :id")
	Optional<Organization> findByIdForUpdate(UUID id);

}
