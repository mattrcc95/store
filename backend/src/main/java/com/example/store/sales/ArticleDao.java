package com.example.store.sales;

import java.util.List;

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

	public long count() {
		return repository.count();
	}

	// The first `limit` articles by code, or the first `limit` after the given code when it is not null.
	public List<Article> findChunk(String afterCode, int limit) {
		return afterCode == null
				? repository.findAllByOrderByCodeAsc(Limit.of(limit))
				: repository.findByCodeGreaterThanOrderByCodeAsc(afterCode, Limit.of(limit));
	}

}
