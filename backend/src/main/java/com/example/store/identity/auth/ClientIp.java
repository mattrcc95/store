package com.example.store.identity.auth;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.stereotype.Component;

// The visitor's IP for the login rate limit. Behind proxies the connection's address is the last proxy's (on
// Render: a Cloudflare edge server, a different one from request to request), so it comes from the header the
// trusted proxy sets (store.security.client-ip-header), never from X-Forwarded-For, whose first entries the
// client itself can write. Without a configured header, or when a request lacks it: the connection's address.
@Component
public class ClientIp {

	private final String header;

	public ClientIp(SecurityProperties properties) {
		this.header = properties.clientIpHeader();
	}

	public String of(HttpServletRequest request) {
		String value = header != null ? request.getHeader(header) : null;
		return value != null && !value.isBlank() ? value.strip() : request.getRemoteAddr();
	}

}
