package com.example.store.sales;

import java.math.BigDecimal;
import java.util.UUID;

public record LineResponse(UUID id, Integer position, UUID articleId, String articleCode, String articleDescription,
                           Integer quantity, BigDecimal priceAtSaleTime, BigDecimal total) {

    public static LineResponse from(Line line) {
        Article article = line.getArticle();
        return new LineResponse(line.getId(), line.getPosition(), article.getId(), article.getCode(), article.getDescription(), line.getQuantity(), line.getPriceAtSaleTime(), line.getTotal());
    }

}
