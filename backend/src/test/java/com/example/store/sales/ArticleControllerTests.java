package com.example.store.sales;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.organization.Organization;
import com.example.store.identity.user.User;

class ArticleControllerTests extends IntegrationTestSupport {

	// ART-001 .. ART-<count>, saved in reverse order so the response order can only come from the sorting.
	private void articles(int count) {
		articleRepository.saveAll(IntStream.iterate(count, i -> i >= 1, i -> i - 1)
				.mapToObj(i -> new Article("ART-%03d".formatted(i), "Article " + i, new BigDecimal(i + ".50")))
				.toList());
	}

	@Test
	void scrollsTheWholeCatalogInChunksOf20WithTheTotalOnlyOnTheFirst() throws Exception {
		articles(45);
		User regular = regular(organization("org"), "regular");

		perform(regular, get("/articles"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.items[0].code").value("ART-001"))
				.andExpect(jsonPath("$.items[0].description").value("Article 1"))
				.andExpect(jsonPath("$.items[0].price").value(1.5))
				.andExpect(jsonPath("$.items[0].id").isNotEmpty())
				.andExpect(jsonPath("$.items[19].code").value("ART-020"))
				.andExpect(jsonPath("$.nextCursor").value("ART-020"))
				.andExpect(jsonPath("$.total").value(45));
		perform(regular, get("/articles").param("after", "ART-020"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.items[0].code").value("ART-021"))
				.andExpect(jsonPath("$.nextCursor").value("ART-040"))
				.andExpect(jsonPath("$.total").doesNotExist());
		perform(regular, get("/articles").param("after", "ART-040"))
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

	// The catalog is global: no organization scoping.
	@Test
	void showsTheSameCatalogToAdminsAndRegularsOfEveryOrganization() throws Exception {
		articles(3);
		Organization a = organization("org_a");
		Organization b = organization("org_b");

		for (User user : new User[] { admin(a, "admin.a"), regular(a, "regular.a"), admin(b, "admin.b") }) {
			perform(user, get("/articles"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.total").value(3));
		}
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

		perform(regular, get("/articles").param("q", "article"))
				.andExpect(jsonPath("$.items.length()").value(20))
				.andExpect(jsonPath("$.nextCursor").value("ART-020"))
				.andExpect(jsonPath("$.total").value(45));
		perform(regular, get("/articles").param("q", "article").param("after", "ART-040"))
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
		perform(superAdmin(), get("/articles")).andExpect(status().isForbidden());
		mockMvc.perform(get("/articles")).andExpect(status().isUnauthorized());
	}

}
