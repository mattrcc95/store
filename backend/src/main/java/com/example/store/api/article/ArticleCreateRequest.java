package com.example.store.api.article;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Payload of POST /articles. Id, code (A-000001, ...) and organization (the caller's) are set by the server.
public record ArticleCreateRequest(
		@NotBlank @Size(max = ArticleCreateRequest.MAX_DESCRIPTION, message = DESCRIPTION_MESSAGE) String description,
		@NotNull
		@DecimalMin(value = "0", message = PRICE_MESSAGE)
		@Digits(integer = 10, fraction = 2, message = PRICE_MESSAGE) BigDecimal price,
		@NotNull @Min(value = 0, message = STOCK_MESSAGE) Integer stock
) {

	public static final int MAX_DESCRIPTION = 255;

	public static final String DESCRIPTION_MESSAGE = "it must be at most " + MAX_DESCRIPTION + " characters";

	// numeric(12, 2) in the database
	public static final String PRICE_MESSAGE = "it must be between 0 and 9999999999.99, with at most 2 decimals";

	public static final String STOCK_MESSAGE = "it must be a whole number of at least 0";

}
