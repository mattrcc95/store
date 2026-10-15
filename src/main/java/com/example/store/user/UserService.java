package com.example.store.user;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

	private final UserDao userDao;

	public UserService(UserDao userDao) {
		this.userDao = userDao;
	}

	@Transactional
	public UserResponse create(UserRequest request) {
		User saved = userDao.save(new User(request.name(), request.surname()));
		return UserResponse.from(saved);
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

}
