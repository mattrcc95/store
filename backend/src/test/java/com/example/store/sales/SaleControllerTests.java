package com.example.store.sales;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.organization.Organization;
import com.example.store.identity.user.User;

class SaleControllerTests extends IntegrationTestSupport {

	Article pen;

	Article notebook;

	User regular;

	@BeforeEach
	void setUp() {
		pen = articleRepository.save(new Article("PEN", "Blue pen", new BigDecimal("2.50")));
		notebook = articleRepository.save(new Article("NOTEBOOK", "A5 notebook", new BigDecimal("4.00")));
		Organization organization = organization("organization_1");
		regular = regular(organization, "regular.one");
	}

	@Test
	void returnsSaleWithLinesOrderedByPosition() throws Exception {
		Sale sale = new Sale(LocalDateTime.of(2026, 10, 19, 10, 15, 30));
		sale.addLine(new Line(2, notebook, 1)); // added out of order on purpose
		sale.addLine(new Line(1, pen, 3));
		sale = saleRepository.save(sale);

		perform(regular, get("/sales/" + sale.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(sale.getId().toString()))
				.andExpect(jsonPath("$.createdAt").value("2026-10-19T10:15:30"))
				.andExpect(jsonPath("$.lines.length()").value(2))
				.andExpect(jsonPath("$.lines[0].position").value(1))
				.andExpect(jsonPath("$.lines[0].articleId").value(pen.getId().toString()))
				.andExpect(jsonPath("$.lines[0].articleCode").value("PEN"))
				.andExpect(jsonPath("$.lines[0].articleDescription").value("Blue pen"))
				.andExpect(jsonPath("$.lines[0].quantity").value(3))
				.andExpect(jsonPath("$.lines[0].priceAtSaleTime").value(2.5))
				.andExpect(jsonPath("$.lines[0].total").value(7.5))
				.andExpect(jsonPath("$.lines[1].position").value(2))
				.andExpect(jsonPath("$.lines[1].articleCode").value("NOTEBOOK"));
	}

	@Test
	void linesKeepThePriceOfTheSaleWhenTheArticlePriceChanges() throws Exception {
		Sale sale = new Sale(LocalDateTime.now());
		sale.addLine(new Line(1, pen, 2));
		sale = saleRepository.save(sale);
		pen.setPrice(new BigDecimal("9.99"));
		articleRepository.save(pen);

		perform(regular, get("/sales/" + sale.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lines[0].priceAtSaleTime").value(2.5))
				.andExpect(jsonPath("$.lines[0].total").value(5.0));
	}

	@Test
	void unknownSaleIs404() throws Exception {
		perform(regular, get("/sales/" + UUID.randomUUID()))
				.andExpect(status().isNotFound());
	}

	@Test
	void malformedIdIs400() throws Exception {
		perform(regular, get("/sales/not-a-uuid"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/sales/" + UUID.randomUUID()))
				.andExpect(status().isUnauthorized());
	}

}
