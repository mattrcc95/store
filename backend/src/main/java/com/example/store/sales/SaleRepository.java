package com.example.store.sales;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

// Plain Repository instead of JpaRepository: the application never deletes sales, so no delete method is
// inherited (they are only removed by hand in the database, e.g. by the organization purge).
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

	// Keyset pagination over an organization's sales, newest first, without their lines: served by the index on
	// (organization_id, created_at), so a chunk costs the same however deep. The id breaks created_at ties.
	List<Sale> findByOrganizationIdOrderByCreatedAtDescIdDesc(UUID organizationId, Limit limit);

	// The sales after (= older than) the given one. "created_at <= :createdAt" bounds the index scan; the rest
	// only sorts out the ties.
	@Query("""
			select s from Sale s
			where s.organizationId = :organizationId
				and s.createdAt <= :createdAt and (s.createdAt < :createdAt or s.id < :id)
			order by s.createdAt desc, s.id desc""")
	List<Sale> findPageAfter(UUID organizationId, LocalDateTime createdAt, UUID id, Limit limit);

	// Number of lines and amount of each given sale, in one grouped query over the index on line.sale_id. Sales
	// without lines are missing from the result.
	@Query("""
			select new com.example.store.sales.SaleLineTotals(l.sale.id, count(l), sum(l.total))
			from Line l
			where l.sale.id in :saleIds
			group by l.sale.id""")
	List<SaleLineTotals> findLineTotals(Collection<UUID> saleIds);

}
