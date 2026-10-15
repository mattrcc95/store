package com.example.store.identity.auth;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import com.example.store.IntegrationTestSupport;

// The setting real deployments must use. (Separate Spring context, so it starts its own Postgres container.)
@TestPropertySource(properties = "store.security.require-https=true")
class HttpsRequirementTests extends IntegrationTestSupport {

	@Test
	void plainHttpIsRedirectedToHttps() throws Exception {
		mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string(HttpHeaders.LOCATION, startsWith("https://")));
		perform(superAdmin(), get("/users/me"))
				.andExpect(status().is3xxRedirection());
	}

	@Test
	void httpsIsServedWithHsts() throws Exception {
		// What Tomcat produces for a TLS connection, or for a proxy's X-Forwarded-Proto: https
		perform(superAdmin(), get("/users/me").with(request -> {
			request.setScheme("https");
			request.setSecure(true);
			request.setServerPort(443);
			return request;
		}))
				.andExpect(status().isOk())
				.andExpect(header().exists("Strict-Transport-Security"));
	}

}
