package com.example.store.identity.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID> {

	boolean existsByUsername(String username);

	Optional<User> findByUsername(String username);

	Optional<User> findByRole(Role role);

	// "Organization_Id" walks the association explicitly (User also has a getOrganizationId() helper).
	// Lists load the organization in the same query, as every response includes its name.
	@EntityGraph(attributePaths = "organization")
	List<User> findAllByOrderByUsernameAsc();

	@EntityGraph(attributePaths = "organization")
	List<User> findAllByOrganization_IdOrderByUsernameAsc(UUID organizationId);

	@EntityGraph(attributePaths = "organization")
	List<User> findAllByOrganization_IdAndRoleOrderByUsernameAsc(UUID organizationId, Role role);

	long countByOrganization_IdAndRole(UUID organizationId, Role role);

	@Modifying(flushAutomatically = true)
	@Query("delete from User u where u.organization.id = :organizationId")
	int deleteAllByOrganizationId(UUID organizationId);

}
