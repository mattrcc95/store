package com.example.store.sales;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.api.article.ArticleChunkResponse;

// ADMIN and REGULAR only (SecurityConfig). Infinite scroll: GET /articles, then GET /articles?after=<nextCursor>
// until nextCursor is null. With q=<text> (on every request of the scroll) only matching articles are returned.
@RestController
@RequestMapping("/articles")
public class ArticleController {

	private final ArticleService articleService;

	public ArticleController(ArticleService articleService) {
		this.articleService = articleService;
	}

	@GetMapping
	public ArticleChunkResponse findChunk(
			@RequestParam(required = false) String q,
			@RequestParam(required = false) String after
	) {
		return articleService.findChunk(q, after);
	}

}
