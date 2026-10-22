package com.example.store.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.store.api.auth.LoginRequest;
import com.example.store.api.auth.TokenResponse;
import com.example.store.common.ApiException;
import com.example.store.identity.user.PasswordHasher;
import com.example.store.identity.user.User;
import com.example.store.identity.user.UserDao;

@Service
public class AuthService {

	private static final Logger log = LoggerFactory.getLogger(AuthService.class);

	// Longest username written to the log; anything a client sends is cut to this.
	private static final int LOGGED_USERNAME_MAX = 64;

	private final UserDao userDao;

	private final PasswordHasher passwordHasher;

	private final TokenService tokenService;

	public AuthService(UserDao userDao, PasswordHasher passwordHasher, TokenService tokenService) {
		this.userDao = userDao;
		this.passwordHasher = passwordHasher;
		this.tokenService = tokenService;
	}

	// Unknown username and wrong password get the same answer, and take the same time (the dummy check), so
	// neither tells whether a username exists. Users migrated without a password (V2 placeholder) never match.
	public TokenResponse login(LoginRequest request) {
		User user = userDao.findByUsername(request.username()).orElse(null);
		boolean valid = user == null
				? passwordHasher.simulateMatch(request.password())
				: passwordHasher.matches(request.password(), user.getPasswordHash());
		if (!valid) {
			// A security signal (e.g. password guessing). The only personal data in the logs: the username tried,
			// never the password.
			log.warn("Login failed: username '{}'", loggable(request.username()));
			throw ApiException.unauthorized("Invalid username or password");
		}
		return new TokenResponse(tokenService.issue(user), "Bearer", tokenService.ttlSeconds());
	}

	// Normalized like a lookup, control characters replaced (no forged log lines), length capped.
	private static String loggable(String username) {
		String clean = User.normalizeUsername(username).replaceAll("\\p{Cntrl}", "?");
		return clean.length() <= LOGGED_USERNAME_MAX ? clean : clean.substring(0, LOGGED_USERNAME_MAX) + "...";
	}

}
