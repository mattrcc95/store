package com.example.store.sales;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// A sale with its lines, ordered by position.
public record SaleResponse(UUID id, UUID organizationId, String createdBy, LocalDateTime createdAt,
		BigDecimal total, int lineCount, List<LineResponse> lines) {

	public static SaleResponse from(Sale sale) {
		return new SaleResponse(sale.getId(), sale.getOrganizationId(), sale.getCreatedBy(), sale.getCreatedAt(),
				sale.getTotal(), sale.getLineCount(), sale.getLines().stream().map(LineResponse::from).toList());
	}

}
