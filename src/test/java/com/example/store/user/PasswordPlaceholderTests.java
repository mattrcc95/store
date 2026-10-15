package com.example.store.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

// V2__add_username_and_password.sql gives pre-existing users this placeholder hash; it must never accept a password.
class PasswordPlaceholderTests {

	private static final String PLACEHOLDER = "{bcrypt}!no-password-set";

	private final PasswordEncoder passwordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

	@Test
	void placeholderHashMatchesNoPassword() {
		assertThat(passwordEncoder.matches("", PLACEHOLDER)).isFalse();
		assertThat(passwordEncoder.matches("!no-password-set", PLACEHOLDER)).isFalse();
		assertThat(passwordEncoder.matches("{bcrypt}!no-password-set", PLACEHOLDER)).isFalse();
	}

}
