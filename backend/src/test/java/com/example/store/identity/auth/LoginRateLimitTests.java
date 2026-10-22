package com.example.store.identity.auth;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.example.store.IntegrationTestSupport;

// The login rate limit through the API: per (IP, username) and per IP, 429 with Retry-After.
class LoginRateLimitTests extends IntegrationTestSupport {

	static final String HOME = "203.0.113.10";

	static final String ELSEWHERE = "198.51.100.20";

	@BeforeEach
	void setUp() {
		admin(organization("organization_1"), "olivia");
	}

	@Test
	void fiveFailuresLockTheUsernameFromThatIpOnly() throws Exception {
		failures(HOME, "olivia", 5);

		// even the right password is refused while locked, before it is checked
		login(HOME, "olivia", PASSWORD).andExpect(status().isTooManyRequests())
				.andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("8[0-9]{2}|900")))
				.andExpect(jsonPath("$.detail").value("Too many failed login attempts: try again in 15 minute(s)"));
		// the real user, from somewhere else, is not locked out
		login(ELSEWHERE, "olivia", PASSWORD).andExpect(status().isOk());
	}

	@Test
	void aSuccessfulLoginClearsTheCount() throws Exception {
		failures(HOME, "olivia", 4);
		login(HOME, "olivia", PASSWORD).andExpect(status().isOk());
		failures(HOME, "olivia", 4);

		login(HOME, "olivia", PASSWORD).andExpect(status().isOk());
	}

	@Test
	void thirtyFailuresLockTheIpForEveryUsername() throws Exception {
		for (int i = 0; i < 30; i++) {
			login(HOME, "nobody" + i, "wrong-password").andExpect(status().isUnauthorized());
		}

		login(HOME, "olivia", PASSWORD).andExpect(status().isTooManyRequests());
		login(ELSEWHERE, "olivia", PASSWORD).andExpect(status().isOk());
	}

	// Usernames are counted as normalized, so changing their case doesn't buy more attempts.
	@Test
	void usernameCaseDoesNotResetTheCount() throws Exception {
		failures(HOME, "olivia", 3);
		failures(HOME, "OLIVIA", 2);

		login(HOME, " Olivia ", PASSWORD).andExpect(status().isTooManyRequests());
	}

	private void failures(String ip, String username, int count) throws Exception {
		for (int i = 0; i < count; i++) {
			login(ip, username, "wrong-password").andExpect(status().isUnauthorized());
		}
	}

	private ResultActions login(String ip, String username, String password) throws Exception {
		return mockMvc.perform(post("/auth/login")
				.with(request -> {
					request.setRemoteAddr(ip);
					return request;
				})
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\": \"" + username + "\", \"password\": \"" + password + "\"}"));
	}

}
