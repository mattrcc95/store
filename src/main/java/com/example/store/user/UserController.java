package com.example.store.user;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
public class UserController {

	private final UserService userService;

	public UserController(UserService userService) {
		this.userService = userService;
	}

	@PostMapping
	public ResponseEntity<UserResponse> create(@Valid @RequestBody UserRequest request) {
		UserResponse created = userService.create(request);
		return ResponseEntity.created(URI.create("/users/" + created.id())).body(created);
	}

	@GetMapping("/{id}")
	public UserResponse findById(@PathVariable @NotNull UUID id) {
		return userService.findById(id);
	}

	@GetMapping
	public List<UserResponse> findAll() {
		return userService.findAll();
	}

	@PatchMapping("/{id}")
	public UserResponse update(@PathVariable @NotNull UUID id, @RequestBody UserPatchRequest request) {
		return userService.update(id, request);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable @NotNull UUID id) {
		userService.delete(id);
		return ResponseEntity.noContent().build();
	}

}
