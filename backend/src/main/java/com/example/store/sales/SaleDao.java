package com.example.store.sales;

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

}
