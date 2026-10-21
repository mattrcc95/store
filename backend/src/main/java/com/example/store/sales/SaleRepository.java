package com.example.store.sales;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleRepository extends JpaRepository<Sale, UUID> {

	// One query: the sale joined with its lines and their articles.
	@EntityGraph(attributePaths = { "lines", "lines.article" })
	Optional<Sale> findWithLinesById(UUID id);

}
