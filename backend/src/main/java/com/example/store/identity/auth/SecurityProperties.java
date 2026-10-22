package com.example.store.identity.auth;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

// store.security.*
//  cors-allowed-origins: browser origins allowed to call the API (e.g. https://shop.example.com); empty = none.
//  require-https: redirect plain-HTTP requests to HTTPS (enable in every real deployment; off for local dev).
//  client-ip-header: the request header holding the visitor's IP, set by a proxy in front of the app that
//    overwrites it (e.g. CF-Connecting-IP behind Cloudflare, as on Render); empty = the connection's address.
//    Only for such a proxy: anywhere else a client could send the header itself and pick its IP.
@ConfigurationProperties("store.security")
public record SecurityProperties(List<String> corsAllowedOrigins, boolean requireHttps, String clientIpHeader) {

	public SecurityProperties {
		corsAllowedOrigins = corsAllowedOrigins == null
				? List.of()
				: corsAllowedOrigins.stream().filter(origin -> !origin.isBlank()).toList();
		clientIpHeader = clientIpHeader == null || clientIpHeader.isBlank() ? null : clientIpHeader.strip();
	}

}
