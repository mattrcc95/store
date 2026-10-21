package com.example.store.sales;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

// A sale in the list: its header with the number of lines and their summed totals (the lines themselves come
// from GET /sales/{id}).
public record SaleSummaryResponse(UUID id, UUID organizationId, LocalDateTime createdAt, long lineCount,
		BigDecimal total) {

	public static SaleSummaryResponse from(Sale sale, SaleLineTotals totals) {
		return new SaleSummaryResponse(sale.getId(), sale.getOrganizationId(), sale.getCreatedAt(), totals.lineCount(),
				totals.total());
	}

}
