package com.example.store.sales;

import java.util.List;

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

}
