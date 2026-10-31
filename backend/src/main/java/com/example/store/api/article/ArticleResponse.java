package com.example.store.api.article;

import java.math.BigDecimal;
import java.util.UUID;

// organizationId null = a common article (read-only); stock null = unlimited.
public record ArticleResponse(
		UUID id,
		UUID organizationId,
		String code,
		String description,
		BigDecimal price,
		Integer stock
) {
}
