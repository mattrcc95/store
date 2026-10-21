package com.example.store.sales;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

// A sale in the list: its header only (the lines come from GET /sales/{id}).
public record SaleSummaryResponse(UUID id, UUID organizationId, String createdBy, LocalDateTime createdAt,
		int lineCount, BigDecimal total) {

	public static SaleSummaryResponse from(Sale sale) {
		return new SaleSummaryResponse(sale.getId(), sale.getOrganizationId(), sale.getCreatedBy(),
				sale.getCreatedAt(), sale.getLineCount(), sale.getTotal());
	}

}
