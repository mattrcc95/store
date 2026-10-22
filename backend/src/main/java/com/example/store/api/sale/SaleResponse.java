package com.example.store.api.sale;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// A sale with its lines, ordered by position.
public record SaleResponse(
		UUID id,
		UUID organizationId,
		String createdBy,
		LocalDateTime createdAt,
		BigDecimal total,
		int lineCount,
		List<LineResponse> lines
) {
}
