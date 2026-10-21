package com.example.store.sales;

import java.math.BigDecimal;
import java.util.UUID;

// priceAtSaleTime is what the line was sold at; articleCurrentPrice is the article's price today.
public record LineResponse(UUID id, Integer position, UUID articleId, String articleCode, String articleDescription,
                           BigDecimal articleCurrentPrice, Integer quantity, BigDecimal priceAtSaleTime,
                           BigDecimal total) {

    public static LineResponse from(Line line) {
        Article article = line.getArticle();
        return new LineResponse(line.getId(), line.getPosition(), article.getId(), article.getCode(),
                article.getDescription(), article.getPrice(), line.getQuantity(), line.getPriceAtSaleTime(),
                line.getTotal());
    }

}
