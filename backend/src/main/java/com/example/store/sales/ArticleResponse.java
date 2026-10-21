package com.example.store.sales;

import java.math.BigDecimal;
import java.util.UUID;

public record ArticleResponse(UUID id, String code, String description, BigDecimal price) {

	public static ArticleResponse from(Article article) {
		return new ArticleResponse(article.getId(), article.getCode(), article.getDescription(), article.getPrice());
	}

}
