package com.example.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.domain.Limit;
import org.springframework.http.MediaType;

import com.example.store.identity.organization.Organization;
import com.example.store.identity.user.User;
import com.example.store.sales.Article;
import com.example.store.sales.Sale;

// The operation logs: INFO when a workflow starts and once it is committed, WARN when it is rejected, and never
// personal data (names, usernames, passwords) except the username of a failed login.
@ExtendWith(OutputCaptureExtension.class)
class OperationLogTests extends IntegrationTestSupport {

	@Test
	void organizationCreationAndRenameAreLogged(CapturedOutput output) throws Exception {
		perform(superAdmin(), post("/organizations"), "{\"name\": \"Taken\"}").andExpect(status().isCreated());
		perform(superAdmin(), post("/organizations"), "{\"name\": \"Acme\"}").andExpect(status().isCreated());
		Organization acme = organizationRepository.findAllByOrderByNameAsc().stream()
				.filter(organization -> organization.getName().equals("Acme"))
				.findFirst()
				.orElseThrow();
		perform(superAdmin(), patch("/organizations/" + acme.getId()), "{\"name\": \"Taken\"}")
				.andExpect(status().isConflict());

		assertThat(output).contains("Organization creation started: name 'Acme'")
				.contains("Organization created: id " + acme.getId())
				.contains("Organization rename started: id " + acme.getId())
				.contains("Organization rename rejected: id " + acme.getId() + ", 409 CONFLICT")
				.doesNotContain("Organization renamed:");
	}

	@Test
	void userCreationAndProfileUpdateAreLoggedWithoutPersonalData(CapturedOutput output) throws Exception {
		User admin = admin(organization("organization_1"), "admin1");

		perform(admin, post("/users"), """
				{"name": "Zelda", "surname": "Quinn", "username": "zelda.quinn", "password": "zelda-password-1"}""")
				.andExpect(status().isCreated());
		User zelda = userRepository.findByUsername("zelda.quinn").orElseThrow();
		perform(zelda, patch("/users/me"), "{\"name\": \"Zed\", \"password\": \"zed-password-2\"}")
				.andExpect(status().isOk());

		assertThat(output).contains("User creation started: by " + admin.getId() + " (ADMIN)")
				.contains("User created: id " + zelda.getId() + ", role REGULAR, organization "
						+ zelda.getOrganizationId() + ", by " + admin.getId())
				.contains("Profile updated: user " + zelda.getId()
						+ ", changed [name, password (all sessions revoked)]")
				.doesNotContain("Zelda", "Quinn", "zelda.quinn", "zelda-password-1", "Zed", "zed-password-2");
	}

	@Test
	void rejectedUserCreationLogsNoInput(CapturedOutput output) throws Exception {
		User admin = admin(organization("organization_1"), "admin1");

		perform(admin, post("/users"), """
				{"name": "Copy", "surname": "Cat", "username": "admin1", "password": "copy-password-1"}""")
				.andExpect(status().isConflict());

		assertThat(output).contains("User creation rejected: by " + admin.getId() + ", 409 CONFLICT")
				.doesNotContain("Username 'admin1'", "copy-password-1");
	}

	@Test
	void saleClosingIsLoggedOnceCommitted(CapturedOutput output) throws Exception {
		Organization organization = organization("organization_1");
		User seller = regular(organization, "seller");
		Article pen = articleRepository.save(new Article("ART-1", "Pen", new BigDecimal("2.50")));

		perform(seller, post("/sales"), "{\"lines\": [{\"articleId\": \"" + pen.getId() + "\", \"quantity\": 3}]}")
				.andExpect(status().isCreated());
		perform(seller, post("/sales"),
				"{\"lines\": [{\"articleId\": \"00000000-0000-0000-0000-000000000000\", \"quantity\": 1}]}")
				.andExpect(status().isBadRequest());

		Sale sale = saleRepository.findByOrganizationIdOrderByCreatedAtDescIdDesc(organization.getId(), Limit.of(1))
				.get(0);
		String started = "Sale closing started: by " + seller.getId() + ", organization " + organization.getId()
				+ ", 1 lines";
		String closed = "Sale closed: id " + sale.getId() + ", organization " + organization.getId()
				+ ", 1 lines, total 7.50";
		assertThat(output).contains(started, closed)
				.contains("Sale closing rejected: by " + seller.getId() + ", 400 BAD_REQUEST on lines[0].articleId")
				.doesNotContain("Name Surname");
		assertThat(output.toString().indexOf(started)).isLessThan(output.toString().indexOf(closed));
	}

	@Test
	void failedLoginIsWarnedWithTheUsernameOnly(CapturedOutput output) throws Exception {
		mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\": \"Somebody\", \"password\": \"guessed-password\"}"))
				.andExpect(status().isUnauthorized());

		assertThat(output).contains("WARN").contains("Login failed: username 'somebody'")
				.doesNotContain("guessed-password");
	}

}
