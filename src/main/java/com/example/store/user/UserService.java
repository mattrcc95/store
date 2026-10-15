package com.example.store.user;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

	// BCrypt only looks at the first 72 bytes of a password; Spring Security rejects longer ones.
	static final int MAX_PASSWORD_BYTES = 72;

	private final UserDao userDao;

	private final PasswordEncoder passwordEncoder;

	public UserService(UserDao userDao, PasswordEncoder passwordEncoder) {
		this.userDao = userDao;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public UserResponse create(UserRequest request) {
		requireUsernameAvailable(request.username());
		User user = new User(request.name(), request.surname(), request.username(), hash(request.password()));
		return UserResponse.from(userDao.save(user));
	}

	public UserResponse findById(UUID id) {
		return UserResponse.from(getOrThrow(id));
	}

	public List<UserResponse> findAll() {
		return userDao.findAll().stream().map(UserResponse::from).toList();
	}

	@Transactional
	public UserResponse update(UUID id, UserPatchRequest request) {
		User user = getOrThrow(id);
		if (request.name() != null) {
			user.setName(request.name());
		}
		if (request.surname() != null) {
			user.setSurname(request.surname());
		}
		if (request.username() != null && !request.username().equals(user.getUsername())) {
			requireUsernameAvailable(request.username());
			user.setUsername(request.username());
		}
		if (request.password() != null) {
			user.setPasswordHash(hash(request.password()));
		}
		return UserResponse.from(user);
	}

	@Transactional
	public void delete(UUID id) {
		if (!userDao.existsById(id)) {
			throw new UserNotFoundException(id);
		}
		userDao.deleteById(id);
	}

	private User getOrThrow(UUID id) {
		return userDao.findById(id).orElseThrow(() -> new UserNotFoundException(id));
	}

	private void requireUsernameAvailable(String username) {
		if (userDao.existsByUsername(username)) {
			throw new UsernameAlreadyTakenException(username);
		}
	}

	private String hash(String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new InvalidPasswordException("it must not exceed " + MAX_PASSWORD_BYTES + " bytes");
		}
		return passwordEncoder.encode(password);
	}

}
