package com.example.store.identity.auth;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

// store.security.*
//  cors-allowed-origins: browser origins allowed to call the API (e.g. https://shop.example.com); empty = none.
//  require-https: redirect plain-HTTP requests to HTTPS (enable in every real deployment; off for local dev).
@ConfigurationProperties("store.security")
public record SecurityProperties(List<String> corsAllowedOrigins, boolean requireHttps) {

	public SecurityProperties {
		corsAllowedOrigins = corsAllowedOrigins == null
				? List.of()
				: corsAllowedOrigins.stream().filter(origin -> !origin.isBlank()).toList();
	}

}
