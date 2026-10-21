package com.example.store.sales;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import com.example.store.common.ApiException;

// Data-access layer: the only class that talks to the sale repository. get* methods throw a 404.
@Component
public class SaleDao {

	private final SaleRepository repository;

	public SaleDao(SaleRepository repository) {
		this.repository = repository;
	}

	public Sale getWithLinesById(UUID id) {
		return repository
				.findWithLinesById(id)
				.orElseThrow(() -> ApiException.notFound("Sale", id));
	}

	// A sale of another organization is answered like a missing one (404).
	public Sale getWithLinesByIdAndOrganizationId(UUID id, UUID organizationId) {
		return repository
				.findWithLinesByIdAndOrganizationId(id, organizationId)
				.orElseThrow(() -> ApiException.notFound("Sale", id));
	}

	// The first `limit` sales of the organization, newest first, or the first `limit` after the cursor when it is
	// not null. Without their lines.
	public List<Sale> findChunk(UUID organizationId, SaleCursor after, int limit) {
		return after == null
				? repository.findByOrganizationIdOrderByCreatedAtDescIdDesc(organizationId, Limit.of(limit))
				: repository.findPageAfter(organizationId, after.createdAt(), after.id(), Limit.of(limit));
	}

	// Line count and amount per sale id; sales without lines get SaleLineTotals.NONE.
	public Map<UUID, SaleLineTotals> findLineTotals(List<Sale> sales) {
		if (sales.isEmpty()) {
			return Map.of();
		}
		Map<UUID, SaleLineTotals> totals = repository.findLineTotals(sales.stream().map(Sale::getId).toList())
				.stream()
				.collect(Collectors.toMap(SaleLineTotals::saleId, Function.identity()));
		return sales.stream().collect(Collectors.toMap(Sale::getId,
				sale -> totals.getOrDefault(sale.getId(), SaleLineTotals.NONE)));
	}

}
