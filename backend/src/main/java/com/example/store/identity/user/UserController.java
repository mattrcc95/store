package com.example.store.identity.user;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.store.api.user.UserCreateRequest;
import com.example.store.api.user.UserPatchRequest;
import com.example.store.api.user.UserResponse;
import com.example.store.identity.auth.AuthenticatedUser;

// Who may call what is decided in SecurityConfig (by role) and UserService/UserAccessPolicy (by target).
@RestController
@RequestMapping("/users")
public class UserController {

	private final UserService userService;

	public UserController(UserService userService) {
		this.userService = userService;
	}

	@PostMapping
	public ResponseEntity<UserResponse> create(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@Valid @RequestBody UserCreateRequest request
	) {
		UserResponse created = userService.create(actor, request);
		return ResponseEntity.created(URI.create("/users/" + created.id())).body(created);
	}

	@GetMapping
	public List<UserResponse> findAll(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@RequestParam(required = false) UUID organizationId
	) {
		return userService.findAll(actor, organizationId);
	}

	@GetMapping("/me")
	public UserResponse findMe(@AuthenticationPrincipal AuthenticatedUser actor) {
		return userService.findMe(actor);
	}

	@PatchMapping("/me")
	public UserResponse updateMe(
			@AuthenticationPrincipal AuthenticatedUser actor,
			@Valid @RequestBody UserPatchRequest request
	) {
		return userService.updateMe(actor, request);
	}

	@GetMapping("/{id}")
	public UserResponse findById(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
		return userService.findById(actor, id);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
		userService.delete(actor, id);
		return ResponseEntity.noContent().build();
	}

}
