package com.example.store.identity.user;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.user.Role;
import com.example.store.api.user.UserCreateRequest;
import com.example.store.api.user.UserPatchRequest;
import com.example.store.api.user.UserResponse;
import com.example.store.common.AfterCommit;
import com.example.store.common.ApiException;
import com.example.store.identity.auth.AuthenticatedUser;
import com.example.store.identity.organization.OrganizationDao;

// Role-level access is already enforced by SecurityConfig; this applies the per-target rules.
// Logs: INFO when a create/profile update starts and once it is committed, WARN when it is rejected. Only ids,
// roles and the names of changed fields: never names, usernames or passwords (no personal data in the logs).
@Service
@Transactional(readOnly = true)
public class UserService {

	private static final Logger log = LoggerFactory.getLogger(UserService.class);

	private final UserDao userDao;

	private final OrganizationDao organizationDao;

	private final PasswordHasher passwordHasher;

	private final UserAccessPolicy accessPolicy;

	private final PasswordResetLinkDao resetLinkDao;

	public UserService(
			UserDao userDao,
			OrganizationDao organizationDao,
			PasswordHasher passwordHasher,
			UserAccessPolicy accessPolicy,
			PasswordResetLinkDao resetLinkDao
	) {
		this.userDao = userDao;
		this.organizationDao = organizationDao;
		this.passwordHasher = passwordHasher;
		this.accessPolicy = accessPolicy;
		this.resetLinkDao = resetLinkDao;
	}

	// SUPER_ADMIN creates an ADMIN in the requested organization; ADMIN creates a REGULAR in their own.
	@Transactional
	public UserResponse create(AuthenticatedUser actor, UserCreateRequest request) {
		log.info("User creation started: by {} ({})", actor.id(), actor.role());
		try {
			requireManager(actor);
			boolean bySuperAdmin = actor.role() == Role.SUPER_ADMIN;
			if (bySuperAdmin && request.organizationId() == null) {
				throw ApiException.invalidField("organizationId", "it is required when creating an ADMIN");
			}
			if (!bySuperAdmin && request.organizationId() != null) {
				throw ApiException.invalidField("organizationId",
						"it must not be set: new users join your organization");
			}
			UUID organizationId = bySuperAdmin ? request.organizationId() : actor.organizationId();
			requireUsernameAvailable(request.username());
			User user = userDao.save(new User(request.name(), request.surname(), request.username(),
					passwordHasher.hash(request.password()), bySuperAdmin ? Role.ADMIN : Role.REGULAR,
					organizationDao.getById(organizationId)));
			UUID id = user.getId();
			Role role = user.getRole();
			AfterCommit.run(() -> log.info("User created: id {}, role {}, organization {}, by {}", id, role,
					organizationId, actor.id()));
			return UserMapper.toResponse(user);
		}
		catch (ApiException ex) {
			log.warn("User creation rejected: by {}, {}", actor.id(), ex.logSummary());
			throw ex;
		}
	}

	// SUPER_ADMIN: everybody (optionally one organization). ADMIN: the REGULARs of their organization.
	public List<UserResponse> findAll(AuthenticatedUser actor, UUID organizationId) {
		requireManager(actor);
		List<User> users;
		if (actor.role() == Role.SUPER_ADMIN) {
			users = organizationId == null ? userDao.findAll() : userDao.findAllByOrganization(organizationId);
		}
		else if (organizationId == null || organizationId.equals(actor.organizationId())) {
			users = userDao.findAllByOrganizationAndRole(actor.organizationId(), Role.REGULAR);
		}
		else {
			users = List.of();
		}
		return users.stream().map(UserMapper::toResponse).toList();
	}

	public UserResponse findById(AuthenticatedUser actor, UUID id) {
		return UserMapper.toResponse(getVisible(actor, id));
	}

	public UserResponse findMe(AuthenticatedUser actor) {
		return UserMapper.toResponse(userDao.getById(actor.id()));
	}

	// Everybody may edit their own profile (never role or organization). The SUPER_ADMIN username is fixed.
	// A new password bumps the token version: all of the user's tokens, including the current one, stop working.
	@Transactional
	public UserResponse updateMe(AuthenticatedUser actor, UserPatchRequest request) {
		log.info("Profile update started: user {}", actor.id());
		try {
			User user = userDao.getById(actor.id());
			List<String> changed = new ArrayList<>();
			if (request.name() != null && !request.name().equals(user.getName())) {
				user.setName(request.name());
				changed.add("name");
			}
			if (request.surname() != null && !request.surname().equals(user.getSurname())) {
				user.setSurname(request.surname());
				changed.add("surname");
			}
			if (request.username() != null
					&& !User.normalizeUsername(request.username()).equals(user.getUsername())) {
				if (user.getRole() == Role.SUPER_ADMIN) {
					throw ApiException.forbidden("The SUPER_ADMIN username cannot be changed");
				}
				requireUsernameAvailable(request.username());
				user.setUsername(request.username());
				changed.add("username");
			}
			if (request.password() != null) {
				user.changePassword(passwordHasher.hash(request.password()));
				// A password reset link handed out earlier would otherwise still undo this change.
				resetLinkDao.deleteAllOf(user.getId());
				changed.add("password (all sessions revoked)");
			}
			if (changed.isEmpty()) {
				log.info("Profile update: user {} unchanged", actor.id());
			}
			else {
				AfterCommit.run(() -> log.info("Profile updated: user {}, changed {}", actor.id(), changed));
			}
			return UserMapper.toResponse(user);
		}
		catch (ApiException ex) {
			log.warn("Profile update rejected: user {}, {}", actor.id(), ex.logSummary());
			throw ex;
		}
	}

	// An organization always keeps at least one ADMIN (it loses the last one only when purged manually in the
	// database: organizations can't be deleted through the API).
	// The organization row is locked first, so two concurrent deletions can't both see "one more ADMIN left".
	@Transactional
	public void delete(AuthenticatedUser actor, UUID id) {
		User target = getVisible(actor, id);
		if (!accessPolicy.canDelete(actor, target)) {
			throw ApiException.forbidden("You cannot delete yourself");
		}
		if (target.getRole() == Role.ADMIN) {
			UUID organizationId = organizationDao.getByIdForUpdate(target.getOrganizationId()).getId();
			if (userDao.countByOrganizationAndRole(organizationId, Role.ADMIN) <= 1) {
				throw ApiException.conflict("User is the last ADMIN of organization " + organizationId
						+ ": an organization always keeps at least one, add another ADMIN first");
			}
		}
		userDao.delete(target);
	}

	// Second line of defense: SecurityConfig already keeps REGULARs away from these endpoints.
	private static void requireManager(AuthenticatedUser actor) {
		if (actor.role() == Role.REGULAR) {
			throw ApiException.forbidden("You are not allowed to manage users");
		}
	}

	// Users outside the caller's reach look exactly like users that don't exist.
	private User getVisible(AuthenticatedUser actor, UUID id) {
		User user = userDao.getById(id);
		if (!accessPolicy.canView(actor, user)) {
			throw ApiException.notFound("User", id);
		}
		return user;
	}

	private void requireUsernameAvailable(String username) {
		if (userDao.existsByUsername(username)) {
			throw ApiException.conflict("Username '" + username + "' is already taken");
		}
	}

}
