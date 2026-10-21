package com.example.store.sales;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

// Plain Repository instead of JpaRepository: sales are permanent, so no delete method is inherited (the V5
// triggers reject deletes in the database anyway; only the organization purge removes sales).
public interface SaleRepository extends Repository<Sale, UUID> {

	Sale save(Sale sale);

	boolean existsById(UUID id);

	long count();

	// One query: the sale joined with its lines and their articles.
	@EntityGraph(attributePaths = { "lines", "lines.article" })
	Optional<Sale> findWithLinesById(UUID id);

	// Same, but only if the sale belongs to the organization.
	@EntityGraph(attributePaths = { "lines", "lines.article" })
	Optional<Sale> findWithLinesByIdAndOrganizationId(UUID id, UUID organizationId);

	// One query: all sales of the organization with their lines and articles, newest first.
	@EntityGraph(attributePaths = { "lines", "lines.article" })
	List<Sale> findAllWithLinesByOrganizationIdOrderByCreatedAtDescIdAsc(UUID organizationId);

}
