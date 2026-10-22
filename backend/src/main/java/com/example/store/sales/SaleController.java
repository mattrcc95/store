package com.example.store.sales;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.api.sale.SaleChunkResponse;
import com.example.store.api.sale.SaleCreateRequest;
import com.example.store.api.sale.SaleResponse;
import com.example.store.identity.auth.AuthenticatedUser;

// Reading: any authenticated user, SaleService scopes by organization. Creating: ADMIN and REGULAR only
// (SecurityConfig).
@RestController
@RequestMapping("/sales")
public class SaleController {

	private final SaleService saleService;

	public SaleController(SaleService saleService) {
		this.saleService = saleService;
	}

	@PostMapping
	public ResponseEntity<SaleResponse> create(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@Valid @RequestBody SaleCreateRequest request
	) {
		SaleResponse created = saleService.create(actor, request);
		return ResponseEntity.created(URI.create("/sales/" + created.id())).body(created);
	}

	// Newest first, in chunks of 20 summaries: GET /sales, then GET /sales?after=<nextCursor> until nextCursor is
	// null (the SUPER_ADMIN adds organizationId to every request).
	@GetMapping
	public SaleChunkResponse findChunk(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@RequestParam(required = false) UUID organizationId,
			@RequestParam(required = false) String after
	) {
		return saleService.findChunk(actor, organizationId, after);
	}

	@GetMapping("/{id}")
	public SaleResponse findById(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
		return saleService.findById(actor, id);
	}

}
