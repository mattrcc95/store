package com.example.store.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.user.User;

// Data from src/test/resources/sales/sales-fixture.sql (see its header for what it contains).
class SaleControllerTests extends IntegrationTestSupport {

	static final String ORG_A = "10000000-0000-0000-0000-00000000000a";

	static final String ORG_B = "10000000-0000-0000-0000-00000000000b";

	static final String ORG_C = "10000000-0000-0000-0000-00000000000c";

	static final String SALE_A1 = "40000000-0000-0000-0000-0000000000a1";

	static final String SALE_A2 = "40000000-0000-0000-0000-0000000000a2";

	static final String SALE_B1 = "40000000-0000-0000-0000-0000000000b1";

	static final String PEN = "30000000-0000-0000-0000-000000000001";

	static final String NOTEBOOK = "30000000-0000-0000-0000-000000000002";

	static final String STAPLER = "30000000-0000-0000-0000-000000000003";

	@Autowired
	DataSource dataSource;

	User adminA;

	User regularA;

	User adminB;

	// Runs after the base class reset (superclass @BeforeEach methods run first); @Sql would run before it.
	@BeforeEach
	void loadFixture() {
		new ResourceDatabasePopulator(new ClassPathResource("sales/sales-fixture.sql")).execute(dataSource);
		adminA = userRepository.findByUsername("admin.a").orElseThrow();
		regularA = userRepository.findByUsername("regular.a").orElseThrow();
		adminB = userRepository.findByUsername("admin.b").orElseThrow();
	}

	@Test
	void returnsOwnSaleWithLinesOrderedByPosition() throws Exception {
		perform(regularA, get("/sales/" + SALE_A1))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(SALE_A1))
				.andExpect(jsonPath("$.organizationId").value(ORG_A))
				.andExpect(jsonPath("$.createdAt").value("2026-10-19T10:15:30"))
				.andExpect(jsonPath("$.createdBy").value("Rita Regular"))
				.andExpect(jsonPath("$.total").value(11.5))
				.andExpect(jsonPath("$.lineCount").value(2))
				.andExpect(jsonPath("$.lines.length()").value(2))
				.andExpect(jsonPath("$.lines[0].position").value(1))
				.andExpect(jsonPath("$.lines[0].articleId").value(PEN))
				.andExpect(jsonPath("$.lines[0].articleCode").value("PEN"))
				.andExpect(jsonPath("$.lines[0].articleDescription").value("Blue pen"))
				.andExpect(jsonPath("$.lines[0].articleCurrentPrice").value(2.5))
				.andExpect(jsonPath("$.lines[0].quantity").value(3))
				.andExpect(jsonPath("$.lines[0].priceAtSaleTime").value(2.5))
				.andExpect(jsonPath("$.lines[0].total").value(7.5))
				.andExpect(jsonPath("$.lines[1].position").value(2))
				.andExpect(jsonPath("$.lines[1].articleCode").value("NOTEBOOK"));
		perform(adminA, get("/sales/" + SALE_A1)).andExpect(status().isOk());
	}

	@Test
	void linesKeepThePriceOfTheSaleWhenTheArticlePriceChanges() throws Exception {
		Article pen = articleRepository.findById(UUID.fromString(PEN)).orElseThrow();
		pen.setPrice(new BigDecimal("9.99"));
		articleRepository.save(pen);

		perform(regularA, get("/sales/" + SALE_A1))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lines[0].priceAtSaleTime").value(2.5))
				.andExpect(jsonPath("$.lines[0].articleCurrentPrice").value(9.99))
				.andExpect(jsonPath("$.lines[0].total").value(7.5))
				.andExpect(jsonPath("$.total").value(11.5));
		perform(regularA, get("/sales/" + SALE_A2)) // sold at 2.00, before the fixture's current 2.50
				.andExpect(jsonPath("$.lines[0].priceAtSaleTime").value(2.0))
				.andExpect(jsonPath("$.lines[0].articleCurrentPrice").value(9.99))
				.andExpect(jsonPath("$.lines[0].total").value(4.0));
	}

	@Test
	void saleOfAnotherOrganizationIs404() throws Exception {
		perform(regularA, get("/sales/" + SALE_B1)).andExpect(status().isNotFound());
		perform(adminA, get("/sales/" + SALE_B1)).andExpect(status().isNotFound());
		perform(adminB, get("/sales/" + SALE_A1)).andExpect(status().isNotFound());
	}

	@Test
	void superAdminSeesSalesOfAnyOrganization() throws Exception {
		perform(superAdmin(), get("/sales/" + SALE_A1))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.organizationId").value(ORG_A));
		perform(superAdmin(), get("/sales/" + SALE_B1))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.organizationId").value(ORG_B));
	}

	@Test
	void unknownSaleIs404() throws Exception {
		perform(regularA, get("/sales/" + UUID.randomUUID())).andExpect(status().isNotFound());
		perform(superAdmin(), get("/sales/" + UUID.randomUUID())).andExpect(status().isNotFound());
	}

	@Test
	void malformedIdIs400() throws Exception {
		perform(regularA, get("/sales/not-a-uuid")).andExpect(status().isBadRequest());
	}

	@Test
	void listsSummariesOfTheOwnOrganizationsSalesNewestFirst() throws Exception {
		for (User user : new User[]{ adminA, regularA }) {
			perform(user, get("/sales"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.items.length()").value(2))
					.andExpect(jsonPath("$.items[0].id").value(SALE_A2))
					.andExpect(jsonPath("$.items[0].organizationId").value(ORG_A))
					.andExpect(jsonPath("$.items[0].createdAt").value("2026-10-20T09:00:00"))
					.andExpect(jsonPath("$.items[0].createdBy").value("Ann Admin"))
					.andExpect(jsonPath("$.items[0].lineCount").value(2))
					.andExpect(jsonPath("$.items[0].total").value(12.5))
					.andExpect(jsonPath("$.items[0].lines").doesNotExist())
					.andExpect(jsonPath("$.items[1].id").value(SALE_A1))
					.andExpect(jsonPath("$.items[1].lineCount").value(2))
					.andExpect(jsonPath("$.items[1].total").value(11.5))
					.andExpect(jsonPath("$.nextCursor").value(nullValue()))
					.andExpect(jsonPath("$.total").doesNotExist());
		}
		perform(adminB, get("/sales"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].id").value(SALE_B1))
				.andExpect(jsonPath("$.items[0].total").value(20.0));
	}

	@Test
	void aSaleWithoutLinesHasZeroLinesAndTotal() throws Exception {
		saleRepository.save(new Sale(UUID.fromString(ORG_C), "Test Seller", LocalDateTime.of(2026, 10, 21, 8, 0)));

		perform(superAdmin(), get("/sales").param("organizationId", ORG_C))
				.andExpect(jsonPath("$.items[0].lineCount").value(0))
				.andExpect(jsonPath("$.items[0].total").value(0));
	}

	// 45 sales, created_at shared by groups of 3 (ties broken by id): scrolling returns each exactly once, in
	// chunks of 20, never going back in time.
	@Test
	void scrollsAllSalesInChunksOf20NewestFirstAcrossTies() throws Exception {
		LocalDateTime start = LocalDateTime.of(2026, 1, 1, 0, 0);
		for (int i = 0; i < 45; i++) {
			saleRepository.save(new Sale(UUID.fromString(ORG_C), "Test Seller", start.plusMinutes(i / 3)));
		}

		List<String> ids = new ArrayList<>();
		List<String> createdAts = new ArrayList<>();
		List<Integer> chunkSizes = new ArrayList<>();
		String cursor = null;
		do {
			MockHttpServletRequestBuilder request = get("/sales").param("organizationId", ORG_C);
			if (cursor != null) {
				request.param("after", cursor);
			}
			String json = perform(superAdmin(), request).andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString();
			List<String> chunkIds = JsonPath.read(json, "$.items[*].id");
			ids.addAll(chunkIds);
			createdAts.addAll(JsonPath.read(json, "$.items[*].createdAt"));
			chunkSizes.add(chunkIds.size());
			cursor = JsonPath.read(json, "$.nextCursor");
		}
		while (cursor != null);

		assertThat(chunkSizes).containsExactly(20, 20, 5);
		assertThat(ids).doesNotHaveDuplicates().hasSize(45);
		assertThat(createdAts).isSortedAccordingTo(Comparator.reverseOrder());
		assertThat(createdAts.get(0)).isEqualTo("2026-01-01T00:14:00");
	}

	@Test
	void malformedCursorIs400() throws Exception {
		for (String cursor : new String[]{ "not-a-cursor", "", "bm90fGF8Y3Vyc29y" }) {
			perform(regularA, get("/sales").param("after", cursor))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.after").exists());
		}
	}

	@Test
	void adminAndRegularMustNotPassAnOrganization() throws Exception {
		for (String organizationId : new String[]{ ORG_A, ORG_B }) {
			perform(regularA, get("/sales").param("organizationId", organizationId))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.organizationId").exists());
			perform(adminA, get("/sales").param("organizationId", organizationId))
					.andExpect(status().isBadRequest());
		}
	}

	@Test
	void superAdminListsTheSalesOfTheGivenOrganization() throws Exception {
		perform(superAdmin(), get("/sales").param("organizationId", ORG_A))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.items[0].id").value(SALE_A2))
				.andExpect(jsonPath("$.items[1].id").value(SALE_A1));
		perform(superAdmin(), get("/sales").param("organizationId", ORG_B))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].id").value(SALE_B1));
		perform(superAdmin(), get("/sales").param("organizationId", ORG_C))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(0))
				.andExpect(jsonPath("$.nextCursor").value(nullValue()));
	}

	@Test
	void superAdminMustPassAnExistingOrganization() throws Exception {
		perform(superAdmin(), get("/sales"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.organizationId").value("it is required"));
		perform(superAdmin(), get("/sales").param("organizationId", UUID.randomUUID().toString()))
				.andExpect(status().isNotFound());
		perform(superAdmin(), get("/sales").param("organizationId", "not-a-uuid"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void salesCannotBeDeletedThroughTheApi() throws Exception {
		for (User user : new User[]{ superAdmin(), adminA, regularA }) {
			perform(user, delete("/sales/" + SALE_A1)).andExpect(status().isMethodNotAllowed());
		}

		perform(regularA, get("/sales/" + SALE_A1)).andExpect(status().isOk());
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/sales/" + SALE_A1)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/sales")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/sales").contentType(MediaType.APPLICATION_JSON).content(saleOf(PEN, 1)))
				.andExpect(status().isUnauthorized());
	}

	// The server sets organization, seller, time, prices and totals; the client only sends articles and
	// quantities. The same article may appear on several lines (the client splits quantities above 20).
	@Test
	void createsASaleForTheCallersOrganization() throws Exception {
		LocalDateTime before = LocalDateTime.now().minusSeconds(1);
		String json = perform(regularA, post("/sales"), saleOf(PEN, 20, STAPLER, 2, PEN, 3))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.organizationId").value(ORG_A))
				.andExpect(jsonPath("$.createdBy").value("Rita Regular"))
				.andExpect(jsonPath("$.lineCount").value(3))
				.andExpect(jsonPath("$.total").value(74.5)) // 20 x 2.50 + 2 x 8.50 + 3 x 2.50
				.andExpect(jsonPath("$.lines[0].position").value(1))
				.andExpect(jsonPath("$.lines[0].articleCode").value("PEN"))
				.andExpect(jsonPath("$.lines[0].quantity").value(20))
				.andExpect(jsonPath("$.lines[0].priceAtSaleTime").value(2.5))
				.andExpect(jsonPath("$.lines[0].total").value(50.0))
				.andExpect(jsonPath("$.lines[1].position").value(2))
				.andExpect(jsonPath("$.lines[1].articleCode").value("STAPLER"))
				.andExpect(jsonPath("$.lines[1].total").value(17.0))
				.andExpect(jsonPath("$.lines[2].position").value(3))
				.andExpect(jsonPath("$.lines[2].articleCode").value("PEN"))
				.andExpect(jsonPath("$.lines[2].quantity").value(3))
				.andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(json, "$.id");
		assertThat(LocalDateTime.parse(JsonPath.read(json, "$.createdAt"))).isAfter(before);

		// Stored as returned, newest in the journal of the organization (any member), invisible to others.
		perform(adminA, get("/sales/" + id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(74.5))
				.andExpect(jsonPath("$.lines.length()").value(3))
				.andExpect(jsonPath("$.lines[2].quantity").value(3));
		perform(adminA, get("/sales"))
				.andExpect(jsonPath("$.items.length()").value(3))
				.andExpect(jsonPath("$.items[0].id").value(id))
				.andExpect(jsonPath("$.items[0].createdBy").value("Rita Regular"))
				.andExpect(jsonPath("$.items[0].lineCount").value(3))
				.andExpect(jsonPath("$.items[0].total").value(74.5));
		perform(adminB, get("/sales/" + id)).andExpect(status().isNotFound());
	}

	@Test
	void createdSaleHasLocationAndBelongsToTheCallersOrganization() throws Exception {
		perform(adminB, post("/sales"), saleOf(NOTEBOOK, 1))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", matchesPattern("/sales/[0-9a-f-]{36}")))
				.andExpect(jsonPath("$.organizationId").value(ORG_B))
				.andExpect(jsonPath("$.createdBy").value("Bob Admin"))
				.andExpect(jsonPath("$.total").value(4.0));
	}

	@Test
	void superAdminCannotSell() throws Exception {
		perform(superAdmin(), post("/sales"), saleOf(PEN, 1)).andExpect(status().isForbidden());

		assertThat(saleRepository.count()).isEqualTo(3);
	}

	@Test
	void invalidSalesAre400AndNotSaved() throws Exception {
		String unknown = UUID.randomUUID().toString();
		Object[][] cases = {
				{ "{}", "lines", "it must not be empty" },
				{ "{\"lines\": []}", "lines", "it must not be empty" },
				{ "{\"lines\": [null]}", "lines[0]", "it must not be null" },
				{ saleOf(PEN, 0), "lines[0].quantity", "it must be between 1 and 20" },
				{ saleOf(PEN, 1, STAPLER, 21), "lines[1].quantity", "it must be between 1 and 20" },
				{ "{\"lines\": [{\"articleId\": \"" + PEN + "\"}]}", "lines[0].quantity", "it must not be null" },
				{ "{\"lines\": [{\"quantity\": 1}]}", "lines[0].articleId", "it must not be null" },
				{ saleOf(PEN, 1, unknown, 1), "lines[1].articleId", "no article has this id" },
				{ "{\"lines\": [], \"total\": 1}", "total", "it is not a recognized field" },
				{ "{\"lines\": [{\"articleId\": \"" + PEN + "\", \"quantity\": 1, \"price\": 0}]}", "price",
						"it is not a recognized field" } };
		for (Object[] c : cases) {
			perform(regularA, post("/sales"), (String) c[0])
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors['" + c[1] + "']").value(c[2]));
		}

		assertThat(saleRepository.count()).isEqualTo(3);
	}

	private Article ownArticle(String organizationId, int stock) {
		return articleRepository.save(new Article(UUID.fromString(organizationId), "A-000001", "Own pen",
				new BigDecimal("3.00"), stock));
	}

	private int stockOf(Article article) {
		return articleRepository.findById(article.getId()).orElseThrow().getStock();
	}

	@Test
	void sellingLowersTheStockAndASaleNeedingMoreThanIsLeftIsRefusedAsAWhole() throws Exception {
		Article own = ownArticle(ORG_A, 5);

		perform(regularA, post("/sales"), saleOf(own.getId(), 3)).andExpect(status().isCreated());
		assertThat(stockOf(own)).isEqualTo(2);

		// 2 + 1 on two lines: the second goes over, nothing is sold (not even the common PEN, unlimited)
		perform(regularA, post("/sales"), saleOf(PEN, 20, own.getId(), 2, own.getId(), 1))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['lines[2].quantity']").value("only 0 left in stock for this line"));
		assertThat(stockOf(own)).isEqualTo(2);
		assertThat(saleRepository.count()).isEqualTo(4);

		// exactly what is left
		perform(adminA, post("/sales"), saleOf(own.getId(), 1, PEN, 20, own.getId(), 1))
				.andExpect(status().isCreated());
		assertThat(stockOf(own)).isZero();
	}

	@Test
	void anotherOrganizationsArticleCannotBeSold() throws Exception {
		Article ofB = ownArticle(ORG_B, 5);

		perform(regularA, post("/sales"), saleOf(ofB.getId(), 1))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['lines[0].articleId']").value("no article has this id"));
		assertThat(stockOf(ofB)).isEqualTo(5);
	}

	// {"lines": [{"articleId": a1, "quantity": q1}, ...]} from alternating article ids and quantities.
	static String saleOf(Object... articlesAndQuantities) {
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < articlesAndQuantities.length; i += 2) {
			lines.add("{\"articleId\": \"" + articlesAndQuantities[i] + "\", \"quantity\": "
					+ articlesAndQuantities[i + 1] + "}");
		}
		return "{\"lines\": [" + String.join(", ", lines) + "]}";
	}

}
