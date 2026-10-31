package com.example.store.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.organization.Organization;
import com.example.store.identity.user.User;

class ArticleControllerTests extends IntegrationTestSupport {

	// Common articles ART-001 .. ART-<count>, saved in reverse order so the response order can only come from the
	// sorting.
	private void articles(int count) {
		articleRepository.saveAll(IntStream.iterate(count, i -> i >= 1, i -> i - 1)
				.mapToObj(i -> new Article("ART-%03d".formatted(i), "Article " + i, new BigDecimal(i + ".50")))
				.toList());
	}

	private static String nextCursor(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.nextCursor");
	}

	@Test
	void scrollsTheWholeCatalogInChunksOf20WithTheTotalOnlyOnTheFirst() throws Exception {
		articles(45);
		User regular = regular(organization("org"), "regular");

		String cursor = nextCursor(perform(regular, get("/articles"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.items[0].code").value("ART-001"))
				.andExpect(jsonPath("$.items[0].description").value("Article 1"))
				.andExpect(jsonPath("$.items[0].price").value(1.5))
				.andExpect(jsonPath("$.items[0].id").isNotEmpty())
				.andExpect(jsonPath("$.items[0].organizationId").value(nullValue()))
				.andExpect(jsonPath("$.items[0].stock").value(nullValue()))
				.andExpect(jsonPath("$.items[19].code").value("ART-020"))
				.andExpect(jsonPath("$.nextCursor").isNotEmpty())
				.andExpect(jsonPath("$.total").value(45)));
		cursor = nextCursor(perform(regular, get("/articles").param("after", cursor))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.items[0].code").value("ART-021"))
				.andExpect(jsonPath("$.items[19].code").value("ART-040"))
				.andExpect(jsonPath("$.total").doesNotExist()));
		perform(regular, get("/articles").param("after", cursor))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(5))
				.andExpect(jsonPath("$.items[4].code").value("ART-045"))
				.andExpect(jsonPath("$.nextCursor").value(nullValue()))
				.andExpect(jsonPath("$.total").doesNotExist());
	}

	@Test
	void hasNoNextCursorWhenTheLastChunkIsExactlyFull() throws Exception {
		articles(20);

		perform(regular(organization("org"), "regular"), get("/articles"))
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.nextCursor").value(nullValue()))
				.andExpect(jsonPath("$.total").value(20));
	}

	@Test
	void returnsAnEmptyChunkForAnEmptyCatalog() throws Exception {
		perform(regular(organization("org"), "regular"), get("/articles"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(0))
				.andExpect(jsonPath("$.nextCursor").value(nullValue()))
				.andExpect(jsonPath("$.total").value(0));
	}

	@Test
	void malformedCursorIs400() throws Exception {
		User regular = regular(organization("org"), "regular");

		for (String cursor : new String[]{ "ART-020", "bm8tc2VwYXJhdG9y", "!!" }) {
			perform(regular, get("/articles").param("after", cursor))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.after").exists());
		}
	}

	private Article ownArticle(Organization organization, String code, String description, int stock) {
		return articleRepository.save(new Article(organization.getId(), code, description, BigDecimal.TEN, stock));
	}

	// Common articles for everybody, each organization's own only for its members.
	@Test
	void everyOrganizationSeesTheCommonArticlesAndItsOwn() throws Exception {
		articles(2);
		Organization a = organization("org_a");
		Organization b = organization("org_b");
		ownArticle(a, "A-000001", "Pen of A", 4);
		ownArticle(b, "A-000001", "Pen of B", 7);

		for (User user : new User[]{ admin(a, "admin.a"), regular(a, "regular.a") }) {
			perform(user, get("/articles"))
					.andExpect(jsonPath("$.items[*].description").value(contains("Pen of A", "Article 1", "Article 2")))
					.andExpect(jsonPath("$.items[0].organizationId").value(a.getId().toString()))
					.andExpect(jsonPath("$.items[0].stock").value(4))
					.andExpect(jsonPath("$.total").value(3));
		}
		perform(admin(b, "admin.b"), get("/articles").param("q", "pen"))
				.andExpect(jsonPath("$.items[*].description").value(contains("Pen of B")))
				.andExpect(jsonPath("$.total").value(1));
	}

	// The same code twice in one organization's view (a common article may have any code): the cursor still
	// separates them, also across a chunk boundary.
	@Test
	void scrollsAcrossArticlesWithTheSameCode() throws Exception {
		Organization org = organization("org");
		articleRepository.saveAll(IntStream.rangeClosed(1, 19)
				.mapToObj(i -> new Article("0-%02d".formatted(i), "Article " + i, BigDecimal.ONE))
				.toList());
		articleRepository.save(new Article("A-000001", "Common twin", BigDecimal.ONE));
		ownArticle(org, "A-000001", "Own twin", 1);
		User regular = regular(org, "regular");

		String firstChunk = perform(regular, get("/articles"))
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.items[19].code").value("A-000001"))
				.andReturn().getResponse().getContentAsString();
		String cursor = JsonPath.read(firstChunk, "$.nextCursor");
		String secondChunk = perform(regular, get("/articles").param("after", cursor))
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].code").value("A-000001"))
				.andExpect(jsonPath("$.nextCursor").value(nullValue()))
				.andReturn().getResponse().getContentAsString();

		assertThat(List.<String>of(JsonPath.read(firstChunk, "$.items[19].description"),
				JsonPath.read(secondChunk, "$.items[0].description")))
				.containsExactlyInAnyOrder("Common twin", "Own twin");
	}

	@Test
	void inStockSkipsArticlesWithNoStockLeft() throws Exception {
		articles(1);
		Organization org = organization("org");
		ownArticle(org, "A-000001", "Sold out pen", 0);
		ownArticle(org, "A-000002", "Last pen", 1);
		User regular = regular(org, "regular");

		perform(regular, get("/articles").param("inStock", "true"))
				.andExpect(jsonPath("$.items[*].description").value(contains("Last pen", "Article 1")))
				.andExpect(jsonPath("$.total").value(2));
		perform(regular, get("/articles").param("inStock", "true").param("q", "pen"))
				.andExpect(jsonPath("$.items[*].description").value(contains("Last pen")))
				.andExpect(jsonPath("$.total").value(1));
		perform(regular, get("/articles"))
				.andExpect(jsonPath("$.total").value(3));
	}

	private void article(String code, String description) {
		articleRepository.save(new Article(code, description, BigDecimal.ONE));
	}

	@Test
	void searchMatchesDescriptionOrCodeAnywhereIgnoringCase() throws Exception {
		article("PEN-1", "Ballpoint pen, black");
		article("PEN-2", "Gel pen");
		article("PCL-1", "Pencil");
		article("STP-1", "Stapler");
		User regular = regular(organization("org"), "regular");

		perform(regular, get("/articles").param("q", "PEN"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].code").value(contains("PCL-1", "PEN-1", "PEN-2")))
				.andExpect(jsonPath("$.nextCursor").value(nullValue()))
				.andExpect(jsonPath("$.total").value(3));
		// code only, lower case, surrounding blanks ignored
		perform(regular, get("/articles").param("q", "  stp "))
				.andExpect(jsonPath("$.items[*].code").value(contains("STP-1")))
				.andExpect(jsonPath("$.total").value(1));
		perform(regular, get("/articles").param("q", "nothing like this"))
				.andExpect(jsonPath("$.items.length()").value(0))
				.andExpect(jsonPath("$.total").value(0));
		// blank = no search
		perform(regular, get("/articles").param("q", " "))
				.andExpect(jsonPath("$.total").value(4));
	}

	@Test
	void searchResultsScrollInChunksWithTheirOwnTotal() throws Exception {
		articles(45);
		article("ZZZ-1", "Stapler");
		User regular = regular(organization("org"), "regular");

		String cursor = nextCursor(perform(regular, get("/articles").param("q", "article"))
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.total").value(45)));
		cursor = nextCursor(perform(regular, get("/articles").param("q", "article").param("after", cursor))
				.andExpect(jsonPath("$.items[19].code").value("ART-040")));
		perform(regular, get("/articles").param("q", "article").param("after", cursor))
				.andExpect(jsonPath("$.items[*].code").value(contains("ART-041", "ART-042", "ART-043", "ART-044", "ART-045")))
				.andExpect(jsonPath("$.nextCursor").value(nullValue()))
				.andExpect(jsonPath("$.total").doesNotExist());
	}

	// % and _ in the typed text are searched literally, not as LIKE wildcards.
	@Test
	void searchTreatsLikeWildcardsAsPlainCharacters() throws Exception {
		article("A-1", "Paper 50% recycled");
		article("A-2", "Paper 500 sheets");
		article("B-1", "snake_case label");
		article("B-2", "snakeXcase label");
		User regular = regular(organization("org"), "regular");

		perform(regular, get("/articles").param("q", "50%"))
				.andExpect(jsonPath("$.items[*].code").value(contains("A-1")));
		perform(regular, get("/articles").param("q", "e_c"))
				.andExpect(jsonPath("$.items[*].code").value(contains("B-1")));
	}

	@Test
	void isForbiddenToTheSuperAdminAndRequiresAToken() throws Exception {
		Article common = articleRepository.save(new Article("ART-1", "Pen", BigDecimal.ONE));

		perform(superAdmin(), get("/articles")).andExpect(status().isForbidden());
		perform(superAdmin(), get("/articles/" + common.getId())).andExpect(status().isForbidden());
		perform(superAdmin(), post("/articles"), "{\"description\": \"Pen\", \"price\": 1, \"stock\": 1}")
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/articles")).andExpect(status().isUnauthorized());
	}

	// ---- one article ----

	@Test
	void returnsACommonOrOwnArticleById() throws Exception {
		Organization org = organization("org");
		Article common = articleRepository.save(new Article("ART-1", "Common pen", new BigDecimal("1.20")));
		Article own = ownArticle(org, "A-000001", "Own pen", 3);
		User regular = regular(org, "regular");

		perform(regular, get("/articles/" + common.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(common.getId().toString()))
				.andExpect(jsonPath("$.code").value("ART-1"))
				.andExpect(jsonPath("$.description").value("Common pen"))
				.andExpect(jsonPath("$.price").value(1.2))
				.andExpect(jsonPath("$.organizationId").value(nullValue()))
				.andExpect(jsonPath("$.stock").value(nullValue()));
		perform(regular, get("/articles/" + own.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.organizationId").value(org.getId().toString()))
				.andExpect(jsonPath("$.stock").value(3));
	}

	@Test
	void anotherOrganizationsArticleIs404LikeAMissingOne() throws Exception {
		Article ofB = ownArticle(organization("org_b"), "A-000001", "Pen of B", 3);
		User adminA = admin(organization("org_a"), "admin.a");
		String body = "{\"description\": \"Mine now\"}";

		perform(adminA, get("/articles/" + ofB.getId())).andExpect(status().isNotFound());
		perform(adminA, patch("/articles/" + ofB.getId()), body).andExpect(status().isNotFound());
		perform(adminA, delete("/articles/" + ofB.getId())).andExpect(status().isNotFound());
		perform(adminA, get("/articles/" + UUID.randomUUID())).andExpect(status().isNotFound());
		perform(adminA, get("/articles/not-a-uuid")).andExpect(status().isBadRequest());

		assertThat(articleRepository.findById(ofB.getId()).orElseThrow().getDescription()).isEqualTo("Pen of B");
	}

	// ---- create ----

	@Test
	void adminCreatesAnArticleOfTheirOrganizationWithAGeneratedCode() throws Exception {
		Organization org = organization("org");
		User admin = admin(org, "admin");

		String json = perform(admin, post("/articles"),
				"{\"description\": \"  Blue pen \", \"price\": 2.5, \"stock\": 10}")
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", matchesPattern("/articles/[0-9a-f-]{36}")))
				.andExpect(jsonPath("$.code").value("A-000001"))
				.andExpect(jsonPath("$.description").value("Blue pen"))
				.andExpect(jsonPath("$.price").value(2.5))
				.andExpect(jsonPath("$.stock").value(10))
				.andExpect(jsonPath("$.organizationId").value(org.getId().toString()))
				.andReturn().getResponse().getContentAsString();
		perform(admin, post("/articles"), "{\"description\": \"Red pen\", \"price\": 0, \"stock\": 0}")
				.andExpect(jsonPath("$.code").value("A-000002"))
				.andExpect(jsonPath("$.stock").value(0));

		Article saved = articleRepository.findById(UUID.fromString(JsonPath.read(json, "$.id"))).orElseThrow();
		assertThat(saved.getOrganizationId()).isEqualTo(org.getId());
		assertThat(saved.getPrice()).isEqualByComparingTo("2.50");
		// visible to the organization's REGULARs
		perform(regular(org, "regular"), get("/articles"))
				.andExpect(jsonPath("$.items[*].code").value(contains("A-000001", "A-000002")));
	}

	@Test
	void codesAreNumberedPerOrganizationAndNeverReused() throws Exception {
		User adminA = admin(organization("org_a"), "admin.a");
		User adminB = admin(organization("org_b"), "admin.b");
		String body = "{\"description\": \"Pen\", \"price\": 1, \"stock\": 1}";

		String first = JsonPath.read(perform(adminA, post("/articles"), body).andReturn().getResponse()
				.getContentAsString(), "$.id");
		perform(adminB, post("/articles"), body).andExpect(jsonPath("$.code").value("A-000001"));
		perform(adminA, delete("/articles/" + first)).andExpect(status().isNoContent());
		perform(adminA, post("/articles"), body).andExpect(jsonPath("$.code").value("A-000002"));
	}

	@Test
	void regularsCannotCreateEditOrDeleteArticles() throws Exception {
		Organization org = organization("org");
		Article own = ownArticle(org, "A-000001", "Pen", 3);
		User regular = regular(org, "regular");

		perform(regular, post("/articles"), "{\"description\": \"Pen\", \"price\": 1, \"stock\": 1}")
				.andExpect(status().isForbidden());
		perform(regular, patch("/articles/" + own.getId()), "{\"stock\": 99}").andExpect(status().isForbidden());
		perform(regular, delete("/articles/" + own.getId())).andExpect(status().isForbidden());

		assertThat(articleRepository.findAll()).singleElement().satisfies(a -> assertThat(a.getStock()).isEqualTo(3));
	}

	@Test
	void invalidArticlesAre400AndNotSaved() throws Exception {
		User admin = admin(organization("org"), "admin");
		String price = "it must be between 0 and 9999999999.99, with at most 2 decimals";
		String stock = "it must be a whole number of at least 0";
		Object[][] cases = {
				{ "{\"price\": 1, \"stock\": 1}", "description", "it must not be blank" },
				{ "{\"description\": \" \", \"price\": 1, \"stock\": 1}", "description", "it must not be blank" },
				{ "{\"description\": \"" + "x".repeat(256) + "\", \"price\": 1, \"stock\": 1}", "description",
						"it must be at most 255 characters" },
				{ "{\"description\": \"Pen\", \"stock\": 1}", "price", "it must not be null" },
				{ "{\"description\": \"Pen\", \"price\": -0.01, \"stock\": 1}", "price", price },
				{ "{\"description\": \"Pen\", \"price\": 1.005, \"stock\": 1}", "price", price },
				{ "{\"description\": \"Pen\", \"price\": 10000000000, \"stock\": 1}", "price", price },
				{ "{\"description\": \"Pen\", \"price\": 1}", "stock", "it must not be null" },
				{ "{\"description\": \"Pen\", \"price\": 1, \"stock\": -1}", "stock", stock },
				{ "{\"description\": \"Pen\", \"price\": 1, \"stock\": 1, \"code\": \"X\"}", "code",
						"it is not a recognized field" },
				{ "{\"description\": \"Pen\", \"price\": 1, \"stock\": 1, \"organizationId\": \"" + UUID.randomUUID()
						+ "\"}", "organizationId", "it is not a recognized field" } };
		for (Object[] c : cases) {
			perform(admin, post("/articles"), (String) c[0])
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors['" + c[1] + "']").value(c[2]));
		}

		assertThat(articleRepository.count()).isZero();
	}

	// ---- edit ----

	@Test
	void adminEditsDescriptionPriceAndStockOfAnOwnArticle() throws Exception {
		Organization org = organization("org");
		Article own = ownArticle(org, "A-000001", "Pen", 3);
		User admin = admin(org, "admin");

		perform(admin, patch("/articles/" + own.getId()), "{\"description\": \" Blue pen \", \"price\": 4.25}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("A-000001"))
				.andExpect(jsonPath("$.description").value("Blue pen"))
				.andExpect(jsonPath("$.price").value(4.25))
				.andExpect(jsonPath("$.stock").value(3));
		perform(admin, patch("/articles/" + own.getId()), "{\"stock\": 0}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.stock").value(0));

		Article saved = articleRepository.findById(own.getId()).orElseThrow();
		assertThat(saved.getDescription()).isEqualTo("Blue pen");
		assertThat(saved.getPrice()).isEqualByComparingTo("4.25");
		assertThat(saved.getStock()).isZero();
	}

	@Test
	void invalidEditsAre400AndChangeNothing() throws Exception {
		Organization org = organization("org");
		Article own = ownArticle(org, "A-000001", "Pen", 3);
		User admin = admin(org, "admin");
		Object[][] cases = {
				{ "{\"description\": \" \"}", "description", "it must not be blank" },
				{ "{\"description\": null}", "description", "it must not be null" },
				{ "{\"price\": null}", "price", "it must not be null" },
				{ "{\"price\": 1.001}", "price", "it must be between 0 and 9999999999.99, with at most 2 decimals" },
				{ "{\"stock\": -1}", "stock", "it must be a whole number of at least 0" },
				{ "{\"code\": \"A-000009\"}", "code", "it is not a recognized field" } };
		for (Object[] c : cases) {
			perform(admin, patch("/articles/" + own.getId()), (String) c[0])
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors['" + c[1] + "']").value(c[2]));
		}

		Article saved = articleRepository.findById(own.getId()).orElseThrow();
		assertThat(saved.getCode()).isEqualTo("A-000001");
		assertThat(saved.getStock()).isEqualTo(3);
	}

	@Test
	void commonArticlesCannotBeEditedOrDeleted() throws Exception {
		Article common = articleRepository.save(new Article("ART-1", "Common pen", BigDecimal.ONE));
		User admin = admin(organization("org"), "admin");

		perform(admin, patch("/articles/" + common.getId()), "{\"description\": \"Mine\"}")
				.andExpect(status().isForbidden());
		perform(admin, delete("/articles/" + common.getId())).andExpect(status().isForbidden());

		assertThat(articleRepository.findById(common.getId()).orElseThrow().getDescription()).isEqualTo("Common pen");
	}

	// ---- delete ----

	@Test
	void adminDeletesAnOwnArticleNeverSold() throws Exception {
		Organization org = organization("org");
		Article own = ownArticle(org, "A-000001", "Pen", 3);
		User admin = admin(org, "admin");

		perform(admin, delete("/articles/" + own.getId())).andExpect(status().isNoContent());

		assertThat(articleRepository.existsById(own.getId())).isFalse();
		perform(admin, get("/articles/" + own.getId())).andExpect(status().isNotFound());
	}

	@Test
	void aSoldArticleCannotBeDeleted() throws Exception {
		Organization org = organization("org");
		Article own = ownArticle(org, "A-000001", "Pen", 3);
		Sale sale = new Sale(org.getId(), "Name Surname", LocalDateTime.now());
		sale.addLine(new Line(1, own, 1));
		saleRepository.save(sale);

		perform(admin(org, "admin"), delete("/articles/" + own.getId()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail")
						.value("This article has been sold: it can't be deleted, past sales keep referring to it"));

		assertThat(articleRepository.findAll()).extracting(Article::getId).isEqualTo(List.of(own.getId()));
	}

}
