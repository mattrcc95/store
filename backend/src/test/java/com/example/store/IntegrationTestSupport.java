package com.example.store;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.example.store.api.user.Role;
import com.example.store.identity.auth.LoginRateLimiter;
import com.example.store.identity.auth.TokenService;
import com.example.store.identity.organization.Organization;
import com.example.store.identity.organization.OrganizationRepository;
import com.example.store.identity.user.User;
import com.example.store.identity.user.UserRepository;
import com.example.store.sales.ArticleRepository;
import com.example.store.sales.SaleRepository;

// Base class of the integration tests: the full application against a Testcontainers Postgres, MockMvc
// (security filters included) and the "test" profile (src/test/resources/application-test.properties).
// All subclasses share one Spring context and one database, reset before each test to just the SUPER_ADMIN.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestSupport {

	protected static final String PASSWORD = "s3cret";

	// Must match store.super-admin.* in application-test.properties.
	protected static final String SUPER_ADMIN_USERNAME = "super.admin";

	protected static final String SUPER_ADMIN_PASSWORD = "super-admin-test-password";

	// BCrypt is deliberately slow: hash the shared password once for the whole run.
	private static String passwordHash;

	@Autowired
	protected MockMvc mockMvc;

	@Autowired
	protected UserRepository userRepository;

	@Autowired
	protected OrganizationRepository organizationRepository;

	@Autowired
	protected SaleRepository saleRepository;

	@Autowired
	protected ArticleRepository articleRepository;

	@Autowired
	protected PasswordEncoder passwordEncoder;

	@Autowired
	protected JdbcTemplate jdbc;
	@Autowired
	protected LoginRateLimiter loginRateLimiter;

	@Autowired
	private TokenService tokenService;

	@BeforeEach
	void resetDatabase() {
		loginRateLimiter.clear();
		// Every organization goes through the database purge (exercising it in every test), taking its users,
		// sales and lines with it. Every user except the SUPER_ADMIN belongs to an organization, so only the
		// articles are left.
		organizationRepository.findAll().forEach(organization -> purgeOrganization(organization.getId()));
		articleRepository.deleteAllInBatch();
		User superAdmin = superAdmin();
		if (!passwordEncoder.matches(SUPER_ADMIN_PASSWORD, superAdmin.getPasswordHash())) {
			superAdmin.changePassword(passwordEncoder.encode(SUPER_ADMIN_PASSWORD));
			userRepository.save(superAdmin);
		}
		if (passwordHash == null) {
			passwordHash = passwordEncoder.encode(PASSWORD);
		}
	}

	// identity.purge_organization, as it is run manually (the API exposes no way to delete an organization).
	// Returns the deleted rows per table.
	protected Map<String, Long> purgeOrganization(UUID organizationId) {
		return jdbc.queryForList("SELECT table_name, deleted FROM identity.purge_organization(?)", organizationId)
				.stream()
				.collect(Collectors.toMap(row -> (String) row.get("table_name"), row -> (Long) row.get("deleted")));
	}

	protected User superAdmin() {
		return userRepository.findByRole(Role.SUPER_ADMIN).orElseThrow();
	}

	protected Organization organization(String name) {
		return organizationRepository.save(new Organization(name));
	}

	protected User admin(Organization organization, String username) {
		return user(organization, username, Role.ADMIN, passwordHash);
	}

	protected User regular(Organization organization, String username) {
		return user(organization, username, Role.REGULAR, passwordHash);
	}

	protected User user(Organization organization, String username, Role role, String passwordHash) {
		return userRepository.save(new User("Name", "Surname", username, passwordHash, role, organization));
	}

	// A real signed token, exactly as POST /auth/login would issue it.
	protected String bearer(User user) {
		return "Bearer " + tokenService.issue(user);
	}

	protected ResultActions perform(User as, MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(as)));
	}

	protected ResultActions perform(User as, MockHttpServletRequestBuilder request, String json) throws Exception {
		return perform(as, request.contentType(MediaType.APPLICATION_JSON).content(json));
	}

}
