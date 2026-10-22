package com.example.store.identity.auth;

import org.springframework.stereotype.Service;

import com.example.store.api.auth.LoginRequest;
import com.example.store.api.auth.TokenResponse;
import com.example.store.common.ApiException;
import com.example.store.identity.user.PasswordHasher;
import com.example.store.identity.user.User;
import com.example.store.identity.user.UserDao;

@Service
public class AuthService {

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
			throw ApiException.unauthorized("Invalid username or password");
		}
		return new TokenResponse(tokenService.issue(user), "Bearer", tokenService.ttlSeconds());
	}

}
