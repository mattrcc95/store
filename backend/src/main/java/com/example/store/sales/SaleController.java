package com.example.store.sales;

import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Any authenticated user (SecurityConfig has no specific rule for /sales yet).
@RestController
@RequestMapping("/sales")
public class SaleController {

	private final SaleService saleService;

	public SaleController(SaleService saleService) {
		this.saleService = saleService;
	}

	@GetMapping("/{id}")
	public ResponseEntity<SaleResponse> findById(@PathVariable @Valid  UUID id) {
		SaleResponse saleResponse = saleService.findById(id);
		return ResponseEntity.ok(saleResponse);
	}

}
