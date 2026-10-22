package com.example.store.identity.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.organization.Organization;

// Forgotten passwords: the user's manager creates a one-time link (3 hours), the user sets a new password with it.
@ExtendWith(OutputCaptureExtension.class)
class PasswordResetTests extends IntegrationTestSupport {

	static final String NEW_PASSWORD = "brand-new-password-1";

	Organization organization;

	User admin;

	User regular;

	@BeforeEach
	void setUp() {
		organization = organization("organization_1");
		admin = admin(organization, "admin1");
		regular = regular(organization, "regular1");
	}

	@Test
	void theUserSetsANewPasswordWithTheLinkAndEverySessionEnds(CapturedOutput output) throws Exception {
		String oldSession = bearer(regular);
		String json = perform(admin, post("/users/" + regular.getId() + "/password-reset"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andReturn().getResponse().getContentAsString();
		String token = JsonPath.read(json, "$.token");
		Instant expiresAt = Instant.parse(JsonPath.read(json, "$.expiresAt"));
		assertThat(expiresAt).isCloseTo(Instant.now().plus(3, ChronoUnit.HOURS), within(1, ChronoUnit.MINUTES));

		reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

		login("regular1", NEW_PASSWORD).andExpect(status().isOk());
		login("regular1", PASSWORD).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/users/me").header("Authorization", oldSession)).andExpect(status().isUnauthorized());
		reset(token, "yet-another-password-1").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.token").value("the link is invalid, expired or already used: ask for a new one"));
		assertThat(output).doesNotContain(token);
	}

	// Only the SHA-256 of the secret is stored: the table alone can't be used to reset a password.
	@Test
	void onlyTheHashOfTheSecretIsStored() throws Exception {
		String token = createLink(admin, regular);

		String stored = jdbc.queryForObject("SELECT token_hash FROM identity.password_reset_link WHERE user_id = ?",
				String.class, regular.getId());
		assertThat(stored).isEqualTo(PasswordResetService.sha256(token)).isNotEqualTo(token);
	}

	@Test
	void whoeverMayDeleteAUserMayCreateTheirLink() throws Exception {
		User otherRegular = regular(organization("organization_2"), "regular2");

		perform(superAdmin(), post("/users/" + admin.getId() + "/password-reset")).andExpect(status().isOk());
		perform(superAdmin(), post("/users/" + regular.getId() + "/password-reset")).andExpect(status().isOk());
		perform(admin, post("/users/" + regular.getId() + "/password-reset")).andExpect(status().isOk());
		// outside the caller's reach: answered as if the user didn't exist
		perform(admin, post("/users/" + otherRegular.getId() + "/password-reset")).andExpect(status().isNotFound());
		perform(admin, post("/users/" + admin.getId() + "/password-reset")).andExpect(status().isNotFound());
		perform(regular, post("/users/" + regular.getId() + "/password-reset")).andExpect(status().isForbidden());
		perform(superAdmin(), post("/users/" + superAdmin().getId() + "/password-reset"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/users/" + regular.getId() + "/password-reset")).andExpect(status().isUnauthorized());
	}

	@Test
	void aNewLinkReplacesThePreviousOne() throws Exception {
		String first = createLink(admin, regular);
		String second = createLink(admin, regular);

		reset(first, NEW_PASSWORD).andExpect(status().isBadRequest());
		reset(second, NEW_PASSWORD).andExpect(status().isNoContent());
	}

	@Test
	void anExpiredLinkIsRefused() throws Exception {
		String token = createLink(admin, regular);
		jdbc.update("UPDATE identity.password_reset_link SET created_at = now() - interval '4 hours', "
				+ "expires_at = now() - interval '1 hour' WHERE user_id = ?", regular.getId());

		reset(token, NEW_PASSWORD).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.token").exists());
		login("regular1", PASSWORD).andExpect(status().isOk());
	}

	@Test
	void aRefusedPasswordLeavesTheLinkUsable() throws Exception {
		String token = createLink(admin, regular);

		reset(token, "short").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
		reset(token, NEW_PASSWORD).andExpect(status().isNoContent());
	}

	// A link handed out before a password change would otherwise undo it.
	@Test
	void changingThePasswordVoidsThePendingLink() throws Exception {
		String token = createLink(admin, regular);

		perform(regular, patch("/users/me"), "{\"password\": \"changed-by-the-user-1\"}").andExpect(status().isOk());

		reset(token, NEW_PASSWORD).andExpect(status().isBadRequest());
		login("regular1", "changed-by-the-user-1").andExpect(status().isOk());
	}

	@Test
	void unknownTokensAndMissingFieldsAreRefused() throws Exception {
		reset("not-a-real-token", NEW_PASSWORD).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.token").exists());
		mockMvc.perform(post("/auth/password-reset").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.token").value("it must not be blank"))
				.andExpect(jsonPath("$.errors.password").value("it must not be blank"));
	}

	private String createLink(User as, User target) throws Exception {
		String json = perform(as, post("/users/" + target.getId() + "/password-reset"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(json, "$.token");
	}

	private ResultActions reset(String token, String password) throws Exception {
		return mockMvc.perform(post("/auth/password-reset").contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\": \"" + token + "\", \"password\": \"" + password + "\"}"));
	}

	private ResultActions login(String username, String password) throws Exception {
		return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\": \"" + username + "\", \"password\": \"" + password + "\"}"));
	}

}
