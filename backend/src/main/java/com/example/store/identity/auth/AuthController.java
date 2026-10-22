package com.example.store.identity.auth;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.api.auth.LoginRequest;
import com.example.store.api.auth.TokenResponse;

// Public endpoint (see SecurityConfig). There is no logout endpoint: tokens are stateless, a client logs out
// by discarding its token; a password change revokes all of a user's tokens.
@RestController
@RequestMapping("/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/login")
	public TokenResponse login(@Valid @RequestBody LoginRequest request) {
		return authService.login(request);
	}

}
