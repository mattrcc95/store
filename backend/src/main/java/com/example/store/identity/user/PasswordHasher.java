package com.example.store.identity.user;

import java.nio.charset.StandardCharsets;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.example.store.common.ApiException;

// Single place for hashing and checking passwords, so every caller applies the same rules.
@Component
public class PasswordHasher {

	// Password policy for every new password (create, change, bootstrap, seed). Existing passwords keep working.
	static final int MIN_PASSWORD_LENGTH = 8;

	// BCrypt only looks at the first 72 bytes of a password; Spring Security rejects longer ones.
	static final int MAX_PASSWORD_BYTES = 72;

	private final PasswordEncoder passwordEncoder;

	// Checked against when the username doesn't exist, so that case costs as much as a wrong password.
	private final String dummyHash;

	public PasswordHasher(PasswordEncoder passwordEncoder) {
		this.passwordEncoder = passwordEncoder;
		this.dummyHash = passwordEncoder.encode("dummy-password-for-constant-time-login");
	}

	public String hash(String rawPassword) {
		if (rawPassword.codePointCount(0, rawPassword.length()) < MIN_PASSWORD_LENGTH) {
			throw ApiException.invalidField("password", "it must be at least " + MIN_PASSWORD_LENGTH + " characters");
		}
		if (isTooLong(rawPassword)) {
			throw ApiException.invalidField("password", "it must not exceed " + MAX_PASSWORD_BYTES + " bytes");
		}
		return passwordEncoder.encode(rawPassword);
	}

	public boolean matches(String rawPassword, String passwordHash) {
		return !isTooLong(rawPassword) && passwordEncoder.matches(rawPassword, passwordHash);
	}

	// Burns the same CPU time as matches() and always fails.
	public boolean simulateMatch(String rawPassword) {
		matches(rawPassword, dummyHash);
		return false;
	}

	private static boolean isTooLong(String rawPassword) {
		return rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
	}

}
