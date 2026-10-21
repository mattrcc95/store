package com.example.store.sales;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.identity.auth.AuthenticatedUser;

// Any authenticated user (SecurityConfig has no specific rule for /sales); SaleService scopes by organization.
@RestController
@RequestMapping("/sales")
public class SaleController {

	private final SaleService saleService;

	public SaleController(SaleService saleService) {
		this.saleService = saleService;
	}

	// Newest first, in chunks of 20 summaries: GET /sales, then GET /sales?after=<nextCursor> until nextCursor is
	// null (the SUPER_ADMIN adds organizationId to every request).
	@GetMapping
	public SaleChunkResponse findChunk(@AuthenticationPrincipal AuthenticatedUser actor,
			@RequestParam(required = false) UUID organizationId, @RequestParam(required = false) String after) {
		return saleService.findChunk(actor, organizationId, after);
	}

	@GetMapping("/{id}")
	public SaleResponse findById(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
		return saleService.findById(actor, id);
	}

}
