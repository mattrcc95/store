package com.example.store.identity.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.store.IntegrationTestSupport;
import com.example.store.api.user.Role;
import com.example.store.identity.organization.Organization;

class UserControllerTests extends IntegrationTestSupport {

	@Autowired
	JdbcTemplate jdbcTemplate;

	Organization org1;

	Organization org2;

	User superAdmin;

	User admin1;

	User regular1a;

	User regular1b;

	User admin2;

	User regular2;

	@BeforeEach
	void setUp() {
		org1 = organization("organization_1");
		org2 = organization("organization_2");
		superAdmin = superAdmin();
		admin1 = admin(org1, "admin1");
		regular1a = regular(org1, "regular1a");
		regular1b = regular(org1, "regular1b");
		admin2 = admin(org2, "admin2");
		regular2 = regular(org2, "regular2");
	}

	private static String createJson(String username, UUID organizationId) {
		return "{\"name\":\"New\",\"surname\":\"User\",\"username\":\"" + username + "\",\"password\":\"password1\""
				+ (organizationId == null ? "" : ",\"organizationId\":\"" + organizationId + "\"") + "}";
	}

	// ---- create ----

	@Test
	void superAdminCreatesAdminInGivenOrganization() throws Exception {
		perform(superAdmin, post("/users"), createJson("new.admin", org2.getId()))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNotEmpty())
				.andExpect(jsonPath("$.username").value("new.admin"))
				.andExpect(jsonPath("$.role").value("ADMIN"))
				.andExpect(jsonPath("$.organization.id").value(org2.getId().toString()))
				.andExpect(jsonPath("$.organization.name").value("organization_2"))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		User stored = userRepository.findByUsername("new.admin").orElseThrow();
		assertThat(stored.getRole()).isEqualTo(Role.ADMIN);
		assertThat(stored.getPasswordHash()).isNotEqualTo("password1");
		assertThat(passwordEncoder.matches("password1", stored.getPasswordHash())).isTrue();
	}

	@Test
	void superAdminMustNameAnExistingOrganization() throws Exception {
		perform(superAdmin, post("/users"), createJson("new.admin", null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.organizationId").value("it is required when creating an ADMIN"));
		perform(superAdmin, post("/users"), createJson("new.admin", UUID.randomUUID()))
				.andExpect(status().isNotFound());

		assertThat(userRepository.existsByUsername("new.admin")).isFalse();
	}

	@Test
	void adminCreatesRegularInOwnOrganization() throws Exception {
		perform(admin1, post("/users"), createJson("new.regular", null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("REGULAR"))
				.andExpect(jsonPath("$.organization.id").value(org1.getId().toString()));
	}

	@Test
	void adminCannotChooseTheOrganization() throws Exception {
		perform(admin1, post("/users"), createJson("new.regular", org2.getId()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.organizationId").exists());
		perform(admin1, post("/users"), createJson("new.regular", org1.getId()))
				.andExpect(status().isBadRequest());

		assertThat(userRepository.existsByUsername("new.regular")).isFalse();
	}

	@Test
	void regularCannotCreateUsers() throws Exception {
		perform(regular1a, post("/users"), createJson("new.regular", null))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));
	}

	@Test
	void createValidatesPayload() throws Exception {
		perform(admin1, post("/users"), "{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not be blank"))
				.andExpect(jsonPath("$.errors.surname").value("it must not be blank"))
				.andExpect(jsonPath("$.errors.username").value("it must not be blank"))
				.andExpect(jsonPath("$.errors.password").value("it must not be blank"));
		perform(admin1, post("/users"), "{\"name\":\" \",\"surname\":\"S\",\"username\":\"u\",\"password\":\"\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not be blank"))
				.andExpect(jsonPath("$.errors.password").value("it must not be blank"));
		perform(admin1, post("/users"), createJson("regular2", null))
				.andExpect(status().isConflict());
		perform(admin1, post("/users"), "{\"name\":\"N\",\"surname\":\"S\",\"username\":\"u\",\"password\":\""
				+ "x".repeat(73) + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.password").value("it must not exceed 72 bytes"));
		perform(admin1, post("/users"), "{\"name\":\"N\",\"surname\":\"S\",\"username\":\"u\",\"password\":\"p\","
				+ "\"role\":\"ADMIN\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.role").value("it is not a recognized field"));

		assertThat(userRepository.existsByUsername("u")).isFalse();
	}

	// ---- read ----

	@Test
	void superAdminListsEverybodyOrOneOrganization() throws Exception {
		perform(superAdmin, get("/users"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].username").value(containsInAnyOrder(
						"super.admin", "admin1", "regular1a", "regular1b", "admin2", "regular2")));
		perform(superAdmin, get("/users").param("organizationId", org2.getId().toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].username").value(containsInAnyOrder("admin2", "regular2")));
	}

	@Test
	void adminListsOnlyRegularsOfOwnOrganization() throws Exception {
		perform(admin1, get("/users"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].username").value(containsInAnyOrder("regular1a", "regular1b")))
				.andExpect(jsonPath("$[0].organization.name").value("organization_1"));
		perform(admin1, get("/users").param("organizationId", org2.getId().toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void regularCannotListOrReadUsers() throws Exception {
		perform(regular1a, get("/users")).andExpect(status().isForbidden());
		perform(regular1a, get("/users/{id}", regular1b.getId())).andExpect(status().isForbidden());
	}

	@Test
	void superAdminReadsAnyUser() throws Exception {
		perform(superAdmin, get("/users/{id}", admin2.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("admin2"))
				.andExpect(jsonPath("$.role").value("ADMIN"));
	}

	@Test
	void adminReadsOnlyRegularsOfOwnOrganization() throws Exception {
		perform(admin1, get("/users/{id}", regular1a.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("regular1a"));
		// outside their reach looks exactly like a missing user
		perform(admin1, get("/users/{id}", regular2.getId())).andExpect(status().isNotFound());
		perform(admin1, get("/users/{id}", admin2.getId())).andExpect(status().isNotFound());
		perform(admin1, get("/users/{id}", superAdmin.getId())).andExpect(status().isNotFound());
		perform(admin1, get("/users/{id}", admin1.getId())).andExpect(status().isNotFound());
		perform(admin1, get("/users/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
		perform(admin1, get("/users/not-a-uuid")).andExpect(status().isBadRequest());
	}

	@Test
	void everybodyReadsThemselves() throws Exception {
		perform(superAdmin, get("/users/me"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("super.admin"))
				.andExpect(jsonPath("$.organization").isEmpty());
		perform(admin1, get("/users/me"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("admin1"))
				.andExpect(jsonPath("$.organization.name").value("organization_1"));
		perform(regular2, get("/users/me"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("regular2"))
				.andExpect(jsonPath("$.role").value("REGULAR"));
	}

	// ---- update (only yourself) ----

	@Test
	void everybodyUpdatesOwnProfilePartially() throws Exception {
		perform(regular1a, patch("/users/me"), "{\"surname\":\"Bianchi\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Name"))
				.andExpect(jsonPath("$.surname").value("Bianchi"))
				.andExpect(jsonPath("$.username").value("regular1a"));

		User reloaded = userRepository.findById(regular1a.getId()).orElseThrow();
		assertThat(reloaded.getSurname()).isEqualTo("Bianchi");
		assertThat(passwordEncoder.matches(PASSWORD, reloaded.getPasswordHash())).isTrue();
	}

	@Test
	void ownUpdateChangesPassword() throws Exception {
		perform(admin1, patch("/users/me"), "{\"password\":\"n3w-password\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.password").doesNotExist());

		User reloaded = userRepository.findById(admin1.getId()).orElseThrow();
		assertThat(passwordEncoder.matches("n3w-password", reloaded.getPasswordHash())).isTrue();
		assertThat(reloaded.getTokenVersion()).isEqualTo(admin1.getTokenVersion() + 1);
	}

	@Test
	void ownUpdateRejectsNullsUnknownFieldsAndTakenUsernames() throws Exception {
		perform(regular1a, patch("/users/me"), "{\"name\":\"Maria\",\"surname\":null}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.surname").value("it must not be null"));
		perform(regular1a, patch("/users/me"), "{\"name\":\"  \",\"password\":\"\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not be blank"))
				.andExpect(jsonPath("$.errors.password").value("it must not be blank"));
		perform(regular1a, patch("/users/me"), "{\"role\":\"ADMIN\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.role").value("it is not a recognized field"));
		perform(regular1a, patch("/users/me"), "{\"organizationId\":\"" + org2.getId() + "\"}")
				.andExpect(status().isBadRequest());
		perform(regular1a, patch("/users/me"), "{\"username\":\"regular2\"}")
				.andExpect(status().isConflict());
		perform(regular1a, patch("/users/me"), "{\"username\":\"regular1a\"}")
				.andExpect(status().isOk());

		User reloaded = userRepository.findById(regular1a.getId()).orElseThrow();
		assertThat(reloaded.getName()).isEqualTo("Name");
		assertThat(reloaded.getRole()).isEqualTo(Role.REGULAR);
		assertThat(reloaded.getOrganizationId()).isEqualTo(org1.getId());
		assertThat(reloaded.getUsername()).isEqualTo("regular1a");
	}

	@Test
	void superAdminCannotChangeUsernameButCanChangeTheRest() throws Exception {
		perform(superAdmin, patch("/users/me"), "{\"username\":\"someone.else\"}")
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.detail").value("The SUPER_ADMIN username cannot be changed"));
		perform(superAdmin, patch("/users/me"), "{\"username\":\"super.admin\",\"name\":\"Sam\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Sam"));

		assertThat(superAdmin().getUsername()).isEqualTo("super.admin");
	}

	@Test
	void nobodyUpdatesOtherUsers() throws Exception {
		perform(superAdmin, patch("/users/{id}", regular1a.getId()), "{\"name\":\"X\"}")
				.andExpect(status().isMethodNotAllowed());
		perform(admin1, patch("/users/{id}", regular1a.getId()), "{\"name\":\"X\"}")
				.andExpect(status().isMethodNotAllowed());

		assertThat(userRepository.findById(regular1a.getId()).orElseThrow().getName()).isEqualTo("Name");
	}

	// ---- delete ----

	@Test
	void adminDeletesRegularsOfOwnOrganizationOnly() throws Exception {
		perform(admin1, delete("/users/{id}", regular1a.getId())).andExpect(status().isNoContent());
		assertThat(userRepository.existsById(regular1a.getId())).isFalse();

		perform(admin1, delete("/users/{id}", regular2.getId())).andExpect(status().isNotFound());
		perform(admin1, delete("/users/{id}", admin2.getId())).andExpect(status().isNotFound());
		perform(admin1, delete("/users/{id}", admin1.getId())).andExpect(status().isNotFound());
		perform(admin1, delete("/users/{id}", superAdmin.getId())).andExpect(status().isNotFound());
		assertThat(userRepository.existsById(regular2.getId())).isTrue();
		assertThat(userRepository.existsById(admin2.getId())).isTrue();
	}

	@Test
	void adminMayDeleteTheLastRegular() throws Exception {
		perform(admin1, delete("/users/{id}", regular1a.getId())).andExpect(status().isNoContent());
		perform(admin1, delete("/users/{id}", regular1b.getId())).andExpect(status().isNoContent());
	}

	@Test
	void regularCannotDelete() throws Exception {
		perform(regular1a, delete("/users/{id}", regular1b.getId())).andExpect(status().isForbidden());
		assertThat(userRepository.existsById(regular1b.getId())).isTrue();
	}

	@Test
	void superAdminDeletesAnyoneButHimselfAndTheLastAdmin() throws Exception {
		perform(superAdmin, delete("/users/{id}", regular2.getId())).andExpect(status().isNoContent());

		perform(superAdmin, delete("/users/{id}", admin2.getId()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value(containsString("add another ADMIN first")));
		assertThat(userRepository.existsById(admin2.getId())).isTrue();

		User secondAdmin = admin(org2, "admin2b");
		perform(superAdmin, delete("/users/{id}", admin2.getId())).andExpect(status().isNoContent());
		perform(superAdmin, delete("/users/{id}", secondAdmin.getId())).andExpect(status().isConflict());

		perform(superAdmin, delete("/users/{id}", superAdmin.getId()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.detail").value("You cannot delete yourself"));
		perform(superAdmin, delete("/users/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
	}

	// ---- password policy ----

	@Test
	void newPasswordsNeedAtLeast8Characters() throws Exception {
		perform(admin1, post("/users"), "{\"name\":\"N\",\"surname\":\"S\",\"username\":\"u\",\"password\":\"short7!\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.password").value("it must be at least 8 characters"));
		perform(regular1a, patch("/users/me"), "{\"password\":\"short7!\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.password").value("it must be at least 8 characters"));
		perform(regular1a, patch("/users/me"), "{\"password\":\"exactly8\"}").andExpect(status().isOk());

		assertThat(userRepository.existsByUsername("u")).isFalse();
	}

	// ---- case-insensitive usernames ----

	@Test
	void usernamesAreStoredTrimmedAndLowerCased() throws Exception {
		perform(admin1, post("/users"), createJson(" New.Regular ", null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.username").value("new.regular"));
		perform(regular1a, patch("/users/me"), "{\"username\":\"Renamed.User\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("renamed.user"));

		assertThat(userRepository.existsByUsername("new.regular")).isTrue();
		assertThat(userRepository.existsByUsername("renamed.user")).isTrue();
	}

	@Test
	void usernamesDifferingOnlyByCaseAreTheSameUsername() throws Exception {
		perform(admin1, post("/users"), createJson("REGULAR1A", null)).andExpect(status().isConflict());
		perform(regular1a, patch("/users/me"), "{\"username\":\"Regular2\"}").andExpect(status().isConflict());
		// your own username in another case is not a change
		perform(regular1a, patch("/users/me"), "{\"username\":\"Regular1A\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("regular1a"));
		perform(superAdmin, patch("/users/me"), "{\"username\":\"Super.Admin\"}").andExpect(status().isOk());
	}

	@Test
	void databaseRejectsCaseVariantsEvenBypassingTheApplication() {
		assertThatThrownBy(() -> jdbcTemplate.update("""
				INSERT INTO identity.users (id, name, surname, username, password_hash, role, organization_id)
				VALUES (gen_random_uuid(), 'X', 'Y', 'Regular1A', 'hash', 'REGULAR', ?)""", org1.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("uk_users_username_lower");
	}

}
