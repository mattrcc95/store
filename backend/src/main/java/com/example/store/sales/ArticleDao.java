package com.example.store.sales;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.example.store.common.ApiException;

// Data-access layer: the only class that talks to the article repository. "Visible" articles are the common
// ones plus the given organization's own; get* methods throw a 404 for any other.
@Component
public class ArticleDao {

	private final ArticleRepository repository;

	private final JdbcTemplate jdbc;

	public ArticleDao(ArticleRepository repository, JdbcTemplate jdbc) {
		this.repository = repository;
		this.jdbc = jdbc;
	}

	public Article save(Article article) {
		return repository.save(article);
	}

	public List<Article> saveAll(List<Article> articles) {
		return repository.saveAll(articles);
	}

	public void delete(Article article) {
		repository.delete(article);
		// now, so a concurrent sale's line hits the foreign key here and not after the service returned
		repository.flush();
	}

	public long count() {
		return repository.count();
	}

	// An article of another organization is answered like a missing one (404).
	public Article getVisibleById(UUID id, UUID organizationId) {
		return repository.findVisibleById(id, organizationId).orElseThrow(() -> ApiException.notFound("Article", id));
	}

	// Same, locked until the transaction ends (see ArticleRepository).
	public Article getVisibleByIdForUpdate(UUID id, UUID organizationId) {
		return repository
				.findVisibleByIdForUpdate(id, organizationId)
				.orElseThrow(() -> ApiException.notFound("Article", id));
	}

	public List<Article> findVisibleForUpdate(Collection<UUID> ids, UUID organizationId) {
		return repository.findVisibleForUpdate(ids, organizationId);
	}

	public boolean isSold(UUID articleId) {
		return repository.isSold(articleId);
	}

	// The next number for the organization's generated codes: one atomic upsert, so concurrent creations never get
	// the same number (the row stays locked until the transaction ends).
	public int nextCodeNumber(UUID organizationId) {
		return jdbc.queryForObject("""
				INSERT INTO sales.article_code_counter (organization_id, last_number) VALUES (?, 1)
				ON CONFLICT (organization_id) DO UPDATE SET last_number = sales.article_code_counter.last_number + 1
				RETURNING last_number""", Integer.class, organizationId);
	}

	// The first `limit` visible articles by code, or the first `limit` after the cursor when it is not null.
	public List<Article> findChunk(UUID organizationId, boolean inStock, ArticleCursor after, int limit) {
		return after == null
				? repository.findVisible(organizationId, inStock, Limit.of(limit))
				: repository.findVisibleAfter(organizationId, inStock, after.code(), after.id(), Limit.of(limit));
	}

	// Same as findChunk, restricted to the articles whose description or code contains the term (any case).
	public List<Article> searchChunk(UUID organizationId, boolean inStock, String term, ArticleCursor after, int limit) {
		String pattern = containsPattern(term);
		return after == null
				? repository.search(organizationId, inStock, pattern, Limit.of(limit))
				: repository.searchAfter(organizationId, inStock, pattern, after.code(), after.id(), Limit.of(limit));
	}

	public long countVisible(UUID organizationId, boolean inStock) {
		return repository.countVisible(organizationId, inStock);
	}

	public long countMatching(UUID organizationId, boolean inStock, String term) {
		return repository.countMatching(organizationId, inStock, containsPattern(term));
	}

	// '%term%' with the term's own LIKE wildcards escaped by '!' (the queries' ESCAPE character), so "50%" or
	// "a_b" are searched literally.
	private static String containsPattern(String term) {
		return "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
	}

}
