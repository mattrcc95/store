package com.example.store.sales;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import com.example.store.common.ApiException;

// Position in the catalog, ordered by code then id (a code may repeat across organizations): the last article
// returned. Sent to clients as an opaque string (base64url of "code|id"), which they pass back as ?after= unchanged.
record ArticleCursor(String code, UUID id) {

	static ArticleCursor after(Article article) {
		return new ArticleCursor(article.getCode(), article.getId());
	}

	String encode() {
		String value = code + "|" + id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
	}

	// A cursor that wasn't produced by encode() is a 400 on the "after" parameter. The id is after the last '|',
	// so a code containing '|' still decodes.
	static ArticleCursor decode(String cursor) {
		try {
			String value = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			int separator = value.lastIndexOf('|');
			if (separator < 0) {
				throw new IllegalArgumentException("no separator");
			}
			return new ArticleCursor(value.substring(0, separator), UUID.fromString(value.substring(separator + 1)));
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.invalidField("after",
					"it is not a valid cursor: pass the nextCursor of the previous chunk");
		}
	}

}
