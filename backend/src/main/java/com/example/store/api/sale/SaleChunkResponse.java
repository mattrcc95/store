package com.example.store.api.sale;

import java.util.List;

// One chunk of an organization's sales, newest first. nextCursor is the value to pass as ?after= for the next
// chunk (null on the last one). No total on purpose: counting up to millions of sales per organization would
// cost more than the chunk itself.
public record SaleChunkResponse(
		List<SaleSummaryResponse> items,
		String nextCursor
) {
}
