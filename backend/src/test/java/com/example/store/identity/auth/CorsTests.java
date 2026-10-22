package com.example.store.identity.auth;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.example.store.IntegrationTestSupport;

// application-test.properties allows the origin http://localhost:3000.
class CorsTests extends IntegrationTestSupport {

	private static final String ALLOWED = "http://localhost:3000";

	@Test
	void preflightFromAllowedOriginIsAnsweredWithoutToken() throws Exception {
		mockMvc.perform(options("/users/me")
						.header(HttpHeaders.ORIGIN, ALLOWED)
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("PATCH")))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, containsString("authorization")))
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
	}

	@Test
	void actualRequestFromAllowedOriginExposesHeaders() throws Exception {
		perform(superAdmin(), get("/users/me").header(HttpHeaders.ORIGIN, ALLOWED))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Location")));
	}

	@Test
	void otherOriginsAreRejected() throws Exception {
		mockMvc.perform(options("/users/me")
						.header(HttpHeaders.ORIGIN, "https://evil.example.com")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
		perform(superAdmin(), get("/users/me").header(HttpHeaders.ORIGIN, "https://evil.example.com"))
				.andExpect(status().isForbidden());
	}

}
