package com.example.store.identity.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.api.auth.LoginRequest;
import com.example.store.api.auth.PasswordResetRequest;
import com.example.store.api.auth.TokenResponse;
import com.example.store.identity.user.PasswordResetService;

// Public endpoints (see SecurityConfig). There is no logout endpoint: tokens are stateless, a client logs out
// by discarding its token; a password change revokes all of a user's tokens.
@RestController
@RequestMapping("/auth")
public class AuthController {

	private final AuthService authService;

	private final PasswordResetService passwordResetService;

	private final ClientIp clientIp;

	public AuthController(AuthService authService, PasswordResetService passwordResetService, ClientIp clientIp) {
		this.authService = authService;
		this.passwordResetService = passwordResetService;
		this.clientIp = clientIp;
	}

	@PostMapping("/login")
	public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
		return authService.login(request, clientIp.of(http));
	}

	// Sets a new password with a reset link's token: no login needed (the user forgot the password).
	@PostMapping("/password-reset")
	public ResponseEntity<Void> resetPassword(@Valid @RequestBody PasswordResetRequest request) {
		passwordResetService.resetPassword(request);
		return ResponseEntity.noContent().build();
	}

}
