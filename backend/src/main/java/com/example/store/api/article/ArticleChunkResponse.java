package com.example.store.api.article;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

// One chunk of the catalog. nextCursor is the code to pass as ?after= for the next chunk (null on the last one).
// total (all articles, or all matches of a search) is only on the first chunk, so scrolling doesn't count the
// table again and again.
public record ArticleChunkResponse(
		List<ArticleResponse> items,
		String nextCursor,
		@JsonInclude(JsonInclude.Include.NON_NULL) Long total
) {
}
