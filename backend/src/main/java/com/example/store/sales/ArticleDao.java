package com.example.store.sales;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

// Data-access layer: the only class that talks to the article repository.
@Component
public class ArticleDao {

	private final ArticleRepository repository;

	public ArticleDao(ArticleRepository repository) {
		this.repository = repository;
	}

	public List<Article> saveAll(List<Article> articles) {
		return repository.saveAll(articles);
	}

	public List<Article> findAllById(Collection<UUID> ids) {
		return repository.findAllById(ids);
	}

	public long count() {
		return repository.count();
	}

	// The first `limit` articles by code, or the first `limit` after the given code when it is not null.
	public List<Article> findChunk(String afterCode, int limit) {
		return afterCode == null
				? repository.findAllByOrderByCodeAsc(Limit.of(limit))
				: repository.findByCodeGreaterThanOrderByCodeAsc(afterCode, Limit.of(limit));
	}

	// Same as findChunk, restricted to the articles whose description or code contains the term (any case).
	public List<Article> searchChunk(String term, String afterCode, int limit) {
		return afterCode == null
				? repository.search(containsPattern(term), Limit.of(limit))
				: repository.searchAfter(containsPattern(term), afterCode, Limit.of(limit));
	}

	public long countMatching(String term) {
		return repository.countMatching(containsPattern(term));
	}

	// '%term%' with the term's own LIKE wildcards escaped by '!' (the queries' ESCAPE character), so "50%" or
	// "a_b" are searched literally.
	private static String containsPattern(String term) {
		return "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
	}

}
