package com.example.store.sales;

import java.util.List;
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

	@GetMapping
	public List<SaleResponse> findAll(@AuthenticationPrincipal AuthenticatedUser actor,
			@RequestParam(required = false) UUID organizationId) {
		return saleService.findAll(actor, organizationId);
	}

	@GetMapping("/{id}")
	public SaleResponse findById(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
		return saleService.findById(actor, id);
	}

}
