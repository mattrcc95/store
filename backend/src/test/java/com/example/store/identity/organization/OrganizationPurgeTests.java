package com.example.store.identity.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.user.User;
import com.example.store.sales.Article;
import com.example.store.sales.Line;
import com.example.store.sales.Sale;

// identity.purge_organization (V2), called directly: what it deletes, what it keeps, and that it finds
// tables created after it (here in a throwaway schema purge_test, dropped after each test).
class OrganizationPurgeTests extends IntegrationTestSupport {

	Organization orgA;

	Organization orgB;

	Sale saleA1;

	Sale saleB1;

	@BeforeEach
	void setUp() {
		orgA = organization("org_a");
		orgB = organization("org_b");
		admin(orgA, "admin.a");
		User regularA = regular(orgA, "regular.a");
		resetLink(regularA);
		resetLink(admin(orgB, "admin.b"));
		Article pen = articleRepository.save(new Article("PEN", "Blue pen", new BigDecimal("2.50")));
		saleA1 = sale(orgA, pen, 2);
		sale(orgA, pen, 1);
		// an article of org A (with its code counter), sold by org A: the line must go before the article
		Article ownPen = articleRepository.save(new Article(orgA.getId(), "A-000001", "Own pen", BigDecimal.ONE, 5));
		jdbc.update("INSERT INTO sales.article_code_counter VALUES (?, 1)", orgA.getId());
		sale(orgA, ownPen, 1);
		saleB1 = sale(orgB, pen, 3);
	}

	// A pending password reset link: reached by the purge through its user.
	private void resetLink(User user) {
		jdbc.update("INSERT INTO identity.password_reset_link (id, user_id, token_hash, created_at, expires_at) "
				+ "VALUES (gen_random_uuid(), ?, md5(random()::text) || md5(random()::text), now(), "
				+ "now() + interval '3 hours')", user.getId());
	}

	@AfterEach
	void dropTestSchema() {
		jdbc.execute("DROP SCHEMA IF EXISTS purge_test CASCADE");
	}

	@Test
	void deletesTheOrganizationWithEverythingReferencingIt() {
		assertThat(purge(orgA)).containsExactlyInAnyOrderEntriesOf(Map.of(
				"identity.organizations", 1L,
				"identity.users", 2L,
				"identity.password_reset_link", 1L,
				"sales.sale", 3L,
				"sales.article", 1L,
				"sales.article_code_counter", 1L,
				"sales.line", 4L));

		assertThat(organizationRepository.existsById(orgA.getId())).isFalse();
		assertThat(count("identity.users WHERE organization_id = ?", orgA.getId())).isZero();
		assertThat(count("sales.sale WHERE organization_id = ?", orgA.getId())).isZero();
		assertThat(count("sales.line WHERE sale_id = ?", saleA1.getId())).isZero();
	}

	@Test
	void keepsOtherOrganizationsTheSuperAdminAndTheArticles() {
		purge(orgA);

		assertThat(organizationRepository.existsById(orgB.getId())).isTrue();
		assertThat(userRepository.findByUsername("admin.b")).isPresent();
		assertThat(saleRepository.existsById(saleB1.getId())).isTrue();
		assertThat(count("sales.line WHERE sale_id = ?", saleB1.getId())).isEqualTo(3);
		assertThat(count("identity.password_reset_link WHERE user_id = ?", userRepository.findByUsername("admin.b")
				.orElseThrow().getId())).as("org B's pending link").isEqualTo(1);
		assertThat(superAdmin()).isNotNull();
		assertThat(articleRepository.count()).isEqualTo(1);
	}

	@Test
	void purgedUsersAreCutOffImmediately() throws Exception {
		String token = bearer(userRepository.findByUsername("admin.a").orElseThrow());

		purge(orgA);

		mockMvc.perform(get("/users/me").header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void onlyTheOwnerMayRunThePurge() {
		assertThat(jdbc.queryForList("""
				SELECT p.proname FROM pg_proc p
				WHERE p.pronamespace = 'identity'::regnamespace
				  AND p.proname IN ('purge_organization', 'purge_rows')
				  AND has_function_privilege('public', p.oid, 'EXECUTE')""", String.class)).isEmpty();
	}

	@Test
	void unknownOrganizationDeletesNothing() {
		assertThat(purgeOrganization(UUID.randomUUID()).values()).containsOnly(0L);

		assertThat(organizationRepository.count()).isEqualTo(2);
		assertThat(saleRepository.count()).isEqualTo(4);
		assertThat(articleRepository.count()).isEqualTo(2);
		assertThat(userRepository.count()).isEqualTo(4); // 3 + the SUPER_ADMIN
	}

	@Test
	void findsTablesCreatedLater() {
		jdbc.execute("""
				CREATE SCHEMA purge_test;
				-- references the organization directly (default NO ACTION)
				CREATE TABLE purge_test.branch (
				    id uuid PRIMARY KEY,
				    organization_id uuid NOT NULL REFERENCES identity.organizations (id),
				    UNIQUE (id, organization_id));
				-- two levels down, through a new table
				CREATE TABLE purge_test.shelf (
				    id uuid PRIMARY KEY,
				    branch_id uuid NOT NULL REFERENCES purge_test.branch (id) ON DELETE RESTRICT);
				-- composite foreign key
				CREATE TABLE purge_test.branch_pair (
				    id uuid PRIMARY KEY,
				    branch_id uuid NOT NULL,
				    organization_id uuid NOT NULL,
				    FOREIGN KEY (branch_id, organization_id) REFERENCES purge_test.branch (id, organization_id));
				-- below an existing table of another module
				CREATE TABLE purge_test.receipt (
				    id uuid PRIMARY KEY,
				    sale_id uuid NOT NULL REFERENCES sales.sale (sale_id));
				-- ON DELETE SET NULL: kept, Postgres clears the reference
				CREATE TABLE purge_test.bookmark (
				    id uuid PRIMARY KEY,
				    organization_id uuid REFERENCES identity.organizations (id) ON DELETE SET NULL);
				""");
		UUID branchA = insertBranch(orgA);
		UUID branchB = insertBranch(orgB);
		jdbc.update("INSERT INTO purge_test.shelf VALUES (gen_random_uuid(), ?), (gen_random_uuid(), ?), "
				+ "(gen_random_uuid(), ?)", branchA, branchA, branchB);
		jdbc.update("INSERT INTO purge_test.branch_pair VALUES (gen_random_uuid(), ?, ?), (gen_random_uuid(), ?, ?)",
				branchA, orgA.getId(), branchB, orgB.getId());
		jdbc.update("INSERT INTO purge_test.receipt VALUES (gen_random_uuid(), ?), (gen_random_uuid(), ?)",
				saleA1.getId(), saleB1.getId());
		UUID bookmarkA = UUID.randomUUID();
		jdbc.update("INSERT INTO purge_test.bookmark VALUES (?, ?)", bookmarkA, orgA.getId());

		Map<String, Long> purged = purge(orgA);

		assertThat(purged).containsEntry("purge_test.branch", 1L)
				.containsEntry("purge_test.shelf", 2L)
				.containsEntry("purge_test.branch_pair", 1L)
				.containsEntry("purge_test.receipt", 1L)
				.containsEntry("sales.sale", 3L)
				.containsEntry("identity.organizations", 1L)
				.doesNotContainKey("purge_test.bookmark");
		assertThat(count("purge_test.branch WHERE id = ?", branchB)).isEqualTo(1);
		assertThat(count("purge_test.shelf WHERE branch_id = ?", branchB)).isEqualTo(1);
		assertThat(count("purge_test.branch_pair WHERE branch_id = ?", branchB)).isEqualTo(1);
		assertThat(count("purge_test.receipt WHERE sale_id = ?", saleB1.getId())).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT organization_id FROM purge_test.bookmark WHERE id = ?", UUID.class,
				bookmarkA)).isNull();
	}

	@Test
	void cyclicForeignKeysAbortThePurgeAndDeleteNothing() {
		jdbc.execute("""
				CREATE SCHEMA purge_test;
				CREATE TABLE purge_test.category (
				    id uuid PRIMARY KEY,
				    organization_id uuid NOT NULL REFERENCES identity.organizations (id),
				    parent_id uuid REFERENCES purge_test.category (id));
				""");
		insertCategory(orgA);

		assertThatThrownBy(() -> purge(orgA)).hasStackTraceContaining("cyclic foreign keys");

		assertThat(organizationRepository.existsById(orgA.getId())).isTrue();
		assertThat(userRepository.findByUsername("admin.a")).isPresent();
		assertThat(saleRepository.existsById(saleA1.getId())).isTrue();
	}

	private Map<String, Long> purge(Organization organization) {
		return purgeOrganization(organization.getId());
	}

	private Sale sale(Organization organization, Article article, int lines) {
		Sale sale = new Sale(organization.getId(), "Purge Tester", LocalDateTime.now());
		for (int position = 1; position <= lines; position++) {
			sale.addLine(new Line(position, article, 1));
		}
		return saleRepository.save(sale);
	}

	private UUID insertBranch(Organization organization) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO purge_test.branch VALUES (?, ?)", id, organization.getId());
		return id;
	}

	private void insertCategory(Organization organization) {
		jdbc.update("INSERT INTO purge_test.category VALUES (gen_random_uuid(), ?, NULL)", organization.getId());
	}

	private long count(String fromWhere, Object parameter) {
		return jdbc.queryForObject("SELECT count(*) FROM " + fromWhere, Long.class, parameter);
	}

}
