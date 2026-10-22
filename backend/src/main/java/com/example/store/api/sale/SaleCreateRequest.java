package com.example.store.api.sale;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

// Payload of POST /sales: only what the client chose. Organization, seller, time, prices and totals are set
// by the server. Lines keep the given order (position 1, 2, ...); the same article may appear on several lines
// (the client splits quantities above SaleLineRequest.MAX_QUANTITY).
public record SaleCreateRequest(
		@NotEmpty List<@NotNull @Valid SaleLineRequest> lines
) {
}
