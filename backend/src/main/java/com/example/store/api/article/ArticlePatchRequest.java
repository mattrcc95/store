package com.example.store.api.article;

import static com.example.store.api.article.ArticleCreateRequest.DESCRIPTION_MESSAGE;
import static com.example.store.api.article.ArticleCreateRequest.MAX_DESCRIPTION;
import static com.example.store.api.article.ArticleCreateRequest.PRICE_MESSAGE;
import static com.example.store.api.article.ArticleCreateRequest.STOCK_MESSAGE;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

// Payload of PATCH /articles/{id}: the same rules as ArticleCreateRequest, every field optional. The code can't
// be changed: sending it is an unknown field (400). Partial update like UserPatchRequest (see there why this is a
// setter-based class): absent = unchanged, explicit null = 400.
public class ArticlePatchRequest {

	@JsonSetter(nulls = Nulls.FAIL)
	@Pattern(regexp = "(?s).*\\S.*", message = "it must not be blank")
	@Size(max = MAX_DESCRIPTION, message = DESCRIPTION_MESSAGE)
	private String description;

	@JsonSetter(nulls = Nulls.FAIL)
	@DecimalMin(value = "0", message = PRICE_MESSAGE)
	@Digits(integer = 10, fraction = 2, message = PRICE_MESSAGE)
	private BigDecimal price;

	@JsonSetter(nulls = Nulls.FAIL)
	@Min(value = 0, message = STOCK_MESSAGE)
	private Integer stock;

	public String description() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public BigDecimal price() {
		return price;
	}

	public void setPrice(BigDecimal price) {
		this.price = price;
	}

	public Integer stock() {
		return stock;
	}

	public void setStock(Integer stock) {
		this.stock = stock;
	}

}
