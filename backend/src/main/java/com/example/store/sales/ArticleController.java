package com.example.store.sales;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.api.article.ArticleChunkResponse;
import com.example.store.api.article.ArticleCreateRequest;
import com.example.store.api.article.ArticlePatchRequest;
import com.example.store.api.article.ArticleResponse;
import com.example.store.identity.auth.AuthenticatedUser;

// Reading: ADMIN and REGULAR; creating, editing, deleting: ADMIN only (SecurityConfig). ArticleService decides
// which articles the caller sees and may change.
@RestController
@RequestMapping("/articles")
public class ArticleController {

	private final ArticleService articleService;

	public ArticleController(ArticleService articleService) {
		this.articleService = articleService;
	}

	// Infinite scroll: GET /articles, then GET /articles?after=<nextCursor> until nextCursor is null. With
	// q=<text> only matching articles are returned, with inStock=true only those that can be sold (both on every
	// request of the scroll).
	@GetMapping
	public ArticleChunkResponse findChunk(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) String after,
			@RequestParam(defaultValue = "false") boolean inStock
	) {
		return articleService.findChunk(actor, q, after, inStock);
	}

	@GetMapping("/{id}")
	public ArticleResponse findById(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
		return articleService.findById(actor, id);
	}

	@PostMapping
	public ResponseEntity<ArticleResponse> create(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@Valid @RequestBody ArticleCreateRequest request
	) {
		ArticleResponse created = articleService.create(actor, request);
		return ResponseEntity.created(URI.create("/articles/" + created.id())).body(created);
	}

	@PatchMapping("/{id}")
	public ArticleResponse update(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@PathVariable UUID id,
			@Valid @RequestBody ArticlePatchRequest request
	) {
		return articleService.update(actor, id, request);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
		articleService.delete(actor, id);
		return ResponseEntity.noContent().build();
	}

}
