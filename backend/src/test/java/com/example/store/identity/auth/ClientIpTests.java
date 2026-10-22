package com.example.store.identity.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTests {

	private final MockHttpServletRequest request = new MockHttpServletRequest();

	{
		request.setRemoteAddr("172.70.1.1"); // the last proxy, e.g. a Cloudflare edge server
	}

	@Test
	void theConfiguredHeaderWins() {
		request.addHeader("CF-Connecting-IP", " 203.0.113.7 ");

		assertThat(clientIp("CF-Connecting-IP").of(request)).isEqualTo("203.0.113.7");
	}

	@Test
	void aRequestWithoutTheHeaderFallsBackToItsConnection() {
		assertThat(clientIp("CF-Connecting-IP").of(request)).isEqualTo("172.70.1.1");
	}

	// Without a trusted proxy the header is just client input: ignored unless configured.
	@Test
	void anUnconfiguredHeaderIsIgnored() {
		request.addHeader("CF-Connecting-IP", "203.0.113.7");

		assertThat(clientIp(" ").of(request)).isEqualTo("172.70.1.1");
	}

	// X-Forwarded-For's first entries are written by the client: never used.
	@Test
	void forwardedForIsNeverRead() {
		request.addHeader("X-Forwarded-For", "198.51.100.99");

		assertThat(clientIp("CF-Connecting-IP").of(request)).isEqualTo("172.70.1.1");
	}

	private static ClientIp clientIp(String header) {
		return new ClientIp(new SecurityProperties(List.of(), false, header));
	}

}
