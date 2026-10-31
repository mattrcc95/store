package com.example.store.sales;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

// "Visible" = the articles an organization sees: the common ones (no organization) and its own.
// The catalog queries take inStock = true to skip articles with no stock left (unlimited stock always counts).
public interface ArticleRepository extends JpaRepository<Article, UUID> {

	// Keyset pagination on (code, id), served by ix_article_code_id: every chunk costs the same, however deep.
	@Query("""
			select a from Article a
			where (a.organizationId is null or a.organizationId = :organizationId)
				and (:inStock = false or a.stock is null or a.stock > 0)
			order by a.code, a.id""")
	List<Article> findVisible(UUID organizationId, boolean inStock, Limit limit);

	@Query("""
			select a from Article a
			where (a.organizationId is null or a.organizationId = :organizationId)
				and (:inStock = false or a.stock is null or a.stock > 0)
				and (a.code > :code or (a.code = :code and a.id > :id))
			order by a.code, a.id""")
	List<Article> findVisibleAfter(UUID organizationId, boolean inStock, String code, UUID id, Limit limit);

	@Query("""
			select count(a) from Article a
			where (a.organizationId is null or a.organizationId = :organizationId)
				and (:inStock = false or a.stock is null or a.stock > 0)""")
	long countVisible(UUID organizationId, boolean inStock);

	// Search: pattern is an ILIKE pattern ('%term%', wildcards in the term escaped with '!'), served by the
	// trigram indexes on description and code (V5).
	@Query("""
			select a from Article a
			where (a.organizationId is null or a.organizationId = :organizationId)
				and (:inStock = false or a.stock is null or a.stock > 0)
				and (a.description ilike :pattern escape '!' or a.code ilike :pattern escape '!')
			order by a.code, a.id""")
	List<Article> search(UUID organizationId, boolean inStock, String pattern, Limit limit);

	@Query("""
			select a from Article a
			where (a.organizationId is null or a.organizationId = :organizationId)
				and (:inStock = false or a.stock is null or a.stock > 0)
				and (a.description ilike :pattern escape '!' or a.code ilike :pattern escape '!')
				and (a.code > :code or (a.code = :code and a.id > :id))
			order by a.code, a.id""")
	List<Article> searchAfter(UUID organizationId, boolean inStock, String pattern, String code, UUID id, Limit limit);

	@Query("""
			select count(a) from Article a
			where (a.organizationId is null or a.organizationId = :organizationId)
				and (:inStock = false or a.stock is null or a.stock > 0)
				and (a.description ilike :pattern escape '!' or a.code ilike :pattern escape '!')""")
	long countMatching(UUID organizationId, boolean inStock, String pattern);

	@Query("""
			select a from Article a
			where a.id = :id and (a.organizationId is null or a.organizationId = :organizationId)""")
	Optional<Article> findVisibleById(UUID id, UUID organizationId);

	// For editing: locked like findVisibleForUpdate, so an edit and a sale of the same article take turns (the
	// edit doesn't write back a stock read before the sale lowered it).
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select a from Article a
			where a.id = :id and (a.organizationId is null or a.organizationId = :organizationId)""")
	Optional<Article> findVisibleByIdForUpdate(UUID id, UUID organizationId);

	// For closing a sale: the visible articles among the ids, locked until the transaction ends so concurrent sales
	// of the same article take turns on its stock. Ordered by id, so two sales always lock in the same order (no
	// deadlock).
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select a from Article a
			where a.id in :ids and (a.organizationId is null or a.organizationId = :organizationId)
			order by a.id""")
	List<Article> findVisibleForUpdate(Collection<UUID> ids, UUID organizationId);

	@Query("select count(l) > 0 from Line l where l.article.id = :articleId")
	boolean isSold(UUID articleId);

}
