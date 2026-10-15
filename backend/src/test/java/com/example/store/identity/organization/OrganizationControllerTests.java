package com.example.store.identity.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.user.User;

class OrganizationControllerTests extends IntegrationTestSupport {

	Organization org1;

	Organization org2;

	User superAdmin;

	@BeforeEach
	void setUp() {
		org1 = organization("organization_1");
		org2 = organization("organization_2");
		superAdmin = superAdmin();
	}

	@Test
	void superAdminCreatesOrganization() throws Exception {
		perform(superAdmin, post("/organizations"), "{\"name\":\"organization_3\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNotEmpty())
				.andExpect(jsonPath("$.name").value("organization_3"));

		assertThat(organizationRepository.existsByName("organization_3")).isTrue();
	}

	@Test
	void createValidatesName() throws Exception {
		perform(superAdmin, post("/organizations"), "{\"name\":\"organization_1\"}")
				.andExpect(status().isConflict());
		perform(superAdmin, post("/organizations"), "{\"name\":\"  \"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not be blank"));
		perform(superAdmin, post("/organizations"), "{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not be blank"));
		perform(superAdmin, post("/organizations"), "{\"name\":\"" + "x".repeat(101) + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not exceed 100 characters"));

		assertThat(organizationRepository.count()).isEqualTo(2);
	}

	@Test
	void superAdminReadsOrganizations() throws Exception {
		perform(superAdmin, get("/organizations"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].name").value("organization_1"))
				.andExpect(jsonPath("$[1].name").value("organization_2"));
		perform(superAdmin, get("/organizations/{id}", org2.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(org2.getId().toString()))
				.andExpect(jsonPath("$.name").value("organization_2"));
		perform(superAdmin, get("/organizations/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
		perform(superAdmin, get("/organizations/not-a-uuid")).andExpect(status().isBadRequest());
	}

	@Test
	void superAdminRenamesOrganization() throws Exception {
		perform(superAdmin, patch("/organizations/{id}", org1.getId()), "{\"name\":\"renamed\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("renamed"));
		perform(superAdmin, patch("/organizations/{id}", org1.getId()), "{\"name\":\"renamed\"}")
				.andExpect(status().isOk());
		perform(superAdmin, patch("/organizations/{id}", org1.getId()), "{\"name\":\"organization_2\"}")
				.andExpect(status().isConflict());
		perform(superAdmin, patch("/organizations/{id}", UUID.randomUUID()), "{\"name\":\"x\"}")
				.andExpect(status().isNotFound());

		assertThat(organizationRepository.findById(org1.getId()).orElseThrow().getName()).isEqualTo("renamed");
	}

	@Test
	void deletingOrganizationDeletesAllItsUsersAndCutsThemOff() throws Exception {
		User admin = admin(org1, "admin1");
		User secondAdmin = admin(org1, "admin1b");
		User regular = regular(org1, "regular1");
		User otherOrgUser = regular(org2, "regular2");
		String adminToken = bearer(admin);

		perform(superAdmin, delete("/organizations/{id}", org1.getId())).andExpect(status().isNoContent());

		assertThat(organizationRepository.existsById(org1.getId())).isFalse();
		assertThat(userRepository.existsById(admin.getId())).isFalse();
		assertThat(userRepository.existsById(secondAdmin.getId())).isFalse();
		assertThat(userRepository.existsById(regular.getId())).isFalse();
		assertThat(userRepository.existsById(otherOrgUser.getId())).isTrue();
		assertThat(userRepository.existsById(superAdmin.getId())).isTrue();
		mockMvc.perform(get("/users/me").header(HttpHeaders.AUTHORIZATION, adminToken))
				.andExpect(status().isUnauthorized());

		perform(superAdmin, delete("/organizations/{id}", org1.getId())).andExpect(status().isNotFound());
	}

	@Test
	void onlySuperAdminManagesOrganizations() throws Exception {
		User admin = admin(org1, "admin1");
		User regular = regular(org1, "regular1");

		for (User user : new User[] { admin, regular }) {
			perform(user, get("/organizations")).andExpect(status().isForbidden());
			perform(user, get("/organizations/{id}", org1.getId())).andExpect(status().isForbidden());
			perform(user, post("/organizations"), "{\"name\":\"x\"}").andExpect(status().isForbidden());
			perform(user, patch("/organizations/{id}", org1.getId()), "{\"name\":\"x\"}")
					.andExpect(status().isForbidden());
			perform(user, delete("/organizations/{id}", org1.getId())).andExpect(status().isForbidden());
		}
		mockMvc.perform(get("/organizations")).andExpect(status().isUnauthorized());

		assertThat(organizationRepository.findById(org1.getId()).orElseThrow().getName()).isEqualTo("organization_1");
	}

}
