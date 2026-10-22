package com.example.store.api.article;

import java.math.BigDecimal;
import java.util.UUID;

public record ArticleResponse(
		UUID id,
		String code,
		String description,
		BigDecimal price
) {
}
