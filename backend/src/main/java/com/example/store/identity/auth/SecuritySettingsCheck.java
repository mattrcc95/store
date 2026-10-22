package com.example.store.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

// Security settings whose defaults suit local development only. Outside the "local" and "test" profiles a
// default left in place is most likely a forgotten env var: warned at startup instead of going unnoticed.
@Component
class SecuritySettingsCheck {

	private static final Logger log = LoggerFactory.getLogger(SecuritySettingsCheck.class);

	private final SecurityProperties properties;

	private final Environment environment;

	SecuritySettingsCheck(SecurityProperties properties, Environment environment) {
		this.properties = properties;
		this.environment = environment;
	}

	@EventListener(ApplicationReadyEvent.class)
	void warnAboutDevelopmentDefaults() {
		if (environment.matchesProfiles("local | test")) {
			return;
		}
		if (!properties.requireHttps()) {
			log.warn("STORE_REQUIRE_HTTPS is not true: plain-HTTP requests are accepted, so tokens may travel "
					+ "unencrypted. Set it to true in every real deployment.");
		}
		if (properties.corsAllowedOrigins().isEmpty()) {
			log.warn("STORE_CORS_ALLOWED_ORIGINS is empty: browsers refuse every call from the front-ends.");
		}
	}

}
