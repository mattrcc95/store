package com.example.store.sales;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

import com.example.store.common.ApiException;

// Position in the newest-first list of sales: the last sale returned. Sent to clients as an opaque string
// (base64url of "createdAt|id"), which they pass back as ?after= unchanged.
record SaleCursor(LocalDateTime createdAt, UUID id) {

	static SaleCursor after(Sale sale) {
		return new SaleCursor(sale.getCreatedAt(), sale.getId());
	}

	String encode() {
		String value = createdAt + "|" + id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
	}

	// A cursor that wasn't produced by encode() is a 400 on the "after" parameter.
	static SaleCursor decode(String cursor) {
		try {
			String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|");
			if (parts.length != 2) {
				throw new IllegalArgumentException("not two parts");
			}
			return new SaleCursor(LocalDateTime.parse(parts[0]), UUID.fromString(parts[1]));
		}
		catch (IllegalArgumentException | DateTimeParseException ex) {
			throw ApiException.invalidField("after",
					"it is not a valid cursor: pass the nextCursor of the previous chunk");
		}
	}

}
