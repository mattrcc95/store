package com.example.store.api.sale;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SaleLineRequest(
		@NotNull UUID articleId,
		@NotNull
		@Min(value = 1, message = QUANTITY_MESSAGE)
		@Max(value = SaleLineRequest.MAX_QUANTITY, message = QUANTITY_MESSAGE) Integer quantity
) {

	// Most pieces of one article a single line may hold.
	public static final int MAX_QUANTITY = 20;

	static final String QUANTITY_MESSAGE = "it must be between 1 and " + MAX_QUANTITY;

}
