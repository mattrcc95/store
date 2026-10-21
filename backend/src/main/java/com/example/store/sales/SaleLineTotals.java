package com.example.store.sales;

import java.math.BigDecimal;
import java.util.UUID;

// Number of lines and their summed totals for one sale (SaleRepository.findLineTotals).
public record SaleLineTotals(UUID saleId, long lineCount, BigDecimal total) {

	static final SaleLineTotals NONE = new SaleLineTotals(null, 0, BigDecimal.ZERO);

}
