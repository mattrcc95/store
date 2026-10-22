package com.example.store.api.sale;

import java.math.BigDecimal;
import java.util.UUID;

// priceAtSaleTime is what the line was sold at; articleCurrentPrice is the article's price today.
public record LineResponse(
		UUID id,
		Integer position,
		UUID articleId,
		String articleCode,
		String articleDescription,
		BigDecimal articleCurrentPrice,
		Integer quantity,
		BigDecimal priceAtSaleTime,
		BigDecimal total
) {
}
