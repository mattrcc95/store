package com.example.store.sales;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// A sale with its lines, ordered by position.
public record SaleResponse(UUID id, UUID organizationId, LocalDateTime createdAt, List<LineResponse> lines) {

	public static SaleResponse from(Sale sale) {
		return new SaleResponse(sale.getId(), sale.getOrganizationId(), sale.getCreatedAt(),
				sale.getLines().stream().map(LineResponse::from).toList());
	}

}
