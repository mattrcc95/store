package com.example.store.sales;

import java.util.List;
import java.util.UUID;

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

	// Saves the sale with its lines (cascade).
	public Sale save(Sale sale) {
		return repository.save(sale);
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
	// not null. Without their lines (the header carries the total and the line count).
	public List<Sale> findChunk(UUID organizationId, SaleCursor after, int limit) {
		return after == null
				? repository.findByOrganizationIdOrderByCreatedAtDescIdDesc(organizationId, Limit.of(limit))
				: repository.findPageAfter(organizationId, after.createdAt(), after.id(), Limit.of(limit));
	}

}
