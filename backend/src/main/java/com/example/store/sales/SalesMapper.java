package com.example.store.sales;

import com.example.store.api.article.ArticleResponse;
import com.example.store.api.sale.LineResponse;
import com.example.store.api.sale.SaleResponse;
import com.example.store.api.sale.SaleSummaryResponse;

// Entities → api DTOs.
final class SalesMapper {

	private SalesMapper() {
	}

	static ArticleResponse toResponse(Article article) {
		return new ArticleResponse(article.getId(), article.getOrganizationId(), article.getCode(),
				article.getDescription(), article.getPrice(), article.getStock());
	}

	// Reads the lines and their articles: load them with the sale (SaleRepository's entity graph).
	static SaleResponse toResponse(Sale sale) {
		return new SaleResponse(
				sale.getId(),
				sale.getOrganizationId(),
				sale.getCreatedBy(),
				sale.getCreatedAt(),
				sale.getTotal(),
				sale.getLineCount(),
				sale.getLines().stream().map(SalesMapper::toResponse).toList()
		);
	}

	static LineResponse toResponse(Line line) {
		Article article = line.getArticle();
		return new LineResponse(
				line.getId(),
				line.getPosition(),
				article.getId(),
				article.getCode(),
				article.getDescription(),
				article.getPrice(),
				line.getQuantity(),
				line.getPriceAtSaleTime(),
				line.getTotal()
		);
	}

	// The header only, without touching the lines.
	static SaleSummaryResponse toSummary(Sale sale) {
		return new SaleSummaryResponse(
				sale.getId(),
				sale.getOrganizationId(),
				sale.getCreatedBy(),
				sale.getCreatedAt(),
				sale.getLineCount(),
				sale.getTotal()
		);
	}

}
