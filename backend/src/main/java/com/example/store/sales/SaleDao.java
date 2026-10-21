package com.example.store.sales;

import java.util.List;
import java.util.UUID;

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

	public List<Sale> findAllWithLinesByOrganizationId(UUID organizationId) {
		return repository.findAllWithLinesByOrganizationIdOrderByCreatedAtDescIdAsc(organizationId);
	}

}
