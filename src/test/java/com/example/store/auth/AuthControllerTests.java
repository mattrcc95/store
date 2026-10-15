package com.example.store.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.spec.SecretKeySpec;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultActions;

import com.example.store.IntegrationTestSupport;
import com.example.store.organization.Organization;
import com.example.store.user.Role;
import com.example.store.user.User;

class AuthControllerTests extends IntegrationTestSupport {

	@Autowired
	JwtEncoder jwtEncoder;

	Organization organization;

	User admin;

	@BeforeEach
	void setUp() {
		organization = organization("organization_1");
		admin = admin(organization, "olivia.bennett");
	}

	private ResultActions login(String username, String password) throws Exception {
		return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
	}

	private String loginBearer(String username, String password) throws Exception {
		String body = login(username, password).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.read(body, "$.accessToken");
	}

	private ResultActions me(String authorization) throws Exception {
		return mockMvc.perform(get("/users/me").header(HttpHeaders.AUTHORIZATION, authorization));
	}

	@Test
	void loginReturnsBearerTokenThatAuthenticatesRequests() throws Exception {
		login("olivia.bennett", PASSWORD)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresIn").value(3600));

		me(loginBearer("olivia.bennett", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(admin.getId().toString()))
				.andExpect(jsonPath("$.role").value("ADMIN"));
	}

	@Test
	void tokenCarriesIdRoleOrganizationAndVersion() throws Exception {
		String token = loginBearer("olivia.bennett", PASSWORD);
		String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);

		assertThat(JsonPath.<String>read(payload, "$.sub")).isEqualTo(admin.getId().toString());
		assertThat(JsonPath.<String>read(payload, "$.username")).isEqualTo("olivia.bennett");
		assertThat(JsonPath.<String>read(payload, "$.role")).isEqualTo("ADMIN");
		assertThat(JsonPath.<String>read(payload, "$.organizationId")).isEqualTo(organization.getId().toString());
		assertThat(JsonPath.<Integer>read(payload, "$.ver")).isZero();
		assertThat(JsonPath.<String>read(payload, "$.iss")).isEqualTo("store");
	}

	@Test
	void usernameIsCaseInsensitiveAtLogin() throws Exception {
		me(loginBearer(" Olivia.BENNETT ", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("olivia.bennett"));
		// the password, of course, stays case-sensitive
		login("olivia.bennett", PASSWORD.toUpperCase()).andExpect(status().isUnauthorized());
	}

	@Test
	void superAdminLogsInWithBootstrapPassword() throws Exception {
		me(loginBearer(SUPER_ADMIN_USERNAME, SUPER_ADMIN_PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value(SUPER_ADMIN_USERNAME))
				.andExpect(jsonPath("$.role").value("SUPER_ADMIN"))
				.andExpect(jsonPath("$.organization").isEmpty());
	}

	@Test
	void wrongPasswordAndUnknownUsernameGetTheSameAnswer() throws Exception {
		String wrongPassword = login("olivia.bennett", "wrong").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value("Invalid username or password"))
				.andReturn().getResponse().getContentAsString();
		String unknownUser = login("nobody", "wrong").andExpect(status().isUnauthorized())
				.andReturn().getResponse().getContentAsString();

		assertThat(unknownUser).isEqualTo(wrongPassword);
	}

	@Test
	void userWithoutPasswordCannotLogIn() throws Exception {
		// The placeholder hash V2 gives users that existed before passwords: not valid BCrypt, matches nothing.
		user(organization, "migrated", Role.REGULAR, "{bcrypt}!no-password-set");

		login("migrated", "").andExpect(status().isUnauthorized());
		login("migrated", "!no-password-set").andExpect(status().isUnauthorized());
		login("migrated", "{bcrypt}!no-password-set").andExpect(status().isUnauthorized());
	}

	@Test
	void passwordLongerThan72BytesIsJustWrong() throws Exception {
		login("olivia.bennett", "x".repeat(73)).andExpect(status().isUnauthorized());
	}

	@Test
	void loginRequiresUsernameAndPassword() throws Exception {
		mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.username").value("it must not be null"))
				.andExpect(jsonPath("$.errors.password").value("it must not be null"));
	}

	@Test
	void requestWithoutTokenIs401ProblemDetail() throws Exception {
		mockMvc.perform(get("/users/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Bearer")))
				.andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("application/problem+json")))
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.detail").value(containsString("Authentication required")));
	}

	@Test
	void malformedTamperedOrForeignTokensAreRejected() throws Exception {
		String[] parts = bearer(admin).split("\\.");
		String payload = parts[1];
		String tampered = parts[0] + "." + payload.substring(0, payload.length() - 2)
				+ (payload.endsWith("A") ? "B" : "A") + payload.charAt(payload.length() - 1) + "." + parts[2];
		JwtEncoder foreignEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
				"another-secret-another-secret-another-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
		String foreign = "Bearer " + encode(foreignEncoder, validClaims().build());

		for (String authorization : new String[] { "Bearer not-a-jwt", tampered, foreign }) {
			me(authorization)
					.andExpect(status().isUnauthorized())
					.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")))
					.andExpect(jsonPath("$.detail").value("Invalid or expired access token"));
		}
	}

	@Test
	void expiredOrWrongIssuerTokensAreRejected() throws Exception {
		Instant past = Instant.now().minusSeconds(7200);
		String expired = encode(jwtEncoder, validClaims().issuedAt(past).expiresAt(past.plusSeconds(3600)).build());
		String wrongIssuer = encode(jwtEncoder, validClaims().issuer("someone-else").build());
		String noExpiry = encode(jwtEncoder, JwtClaimsSet.builder().issuer("store").subject(admin.getId().toString())
				.claim("ver", 0).build());

		for (String token : new String[] { expired, wrongIssuer, noExpiry }) {
			me("Bearer " + token).andExpect(status().isUnauthorized());
		}
		// sanity check: the same claims, valid, are accepted
		me("Bearer " + encode(jwtEncoder, validClaims().build())).andExpect(status().isOk());
	}

	@Test
	void deletedUserIsCutOffImmediately() throws Exception {
		String token = bearer(admin);
		me(token).andExpect(status().isOk());

		userRepository.delete(admin);

		me(token).andExpect(status().isUnauthorized());
	}

	@Test
	void passwordChangeRevokesEveryTokenOfTheUser() throws Exception {
		String first = loginBearer("olivia.bennett", PASSWORD);
		String second = loginBearer("olivia.bennett", PASSWORD);

		mockMvc.perform(patch("/users/me").header(HttpHeaders.AUTHORIZATION, first)
				.contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"n3w-password\"}"))
				.andExpect(status().isOk());

		me(first).andExpect(status().isUnauthorized());
		me(second).andExpect(status().isUnauthorized());
		login("olivia.bennett", PASSWORD).andExpect(status().isUnauthorized());
		me(loginBearer("olivia.bennett", "n3w-password")).andExpect(status().isOk());
	}

	@Test
	void otherProfileChangesKeepTheTokenValid() throws Exception {
		String token = bearer(admin);

		perform(admin, patch("/users/me"), "{\"username\":\"olivia.b\",\"name\":\"Liv\"}").andExpect(status().isOk());

		me(token).andExpect(status().isOk()).andExpect(jsonPath("$.username").value("olivia.b"));
	}

	private JwtClaimsSet.Builder validClaims() {
		Instant now = Instant.now();
		return JwtClaimsSet.builder().issuer("store").issuedAt(now).expiresAt(now.plusSeconds(600))
				.subject(admin.getId().toString()).claim("ver", 0);
	}

	private static String encode(JwtEncoder encoder, JwtClaimsSet claims) {
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

}
