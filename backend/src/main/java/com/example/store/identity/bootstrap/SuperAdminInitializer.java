package com.example.store.identity.bootstrap;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.user.Role;
import com.example.store.identity.user.PasswordHasher;
import com.example.store.identity.user.User;
import com.example.store.identity.user.UserDao;

// Guarantees at every startup that the single SUPER_ADMIN exists and is the configured one
// (store.super-admin.username).
// Creates it on first start; afterwards does nothing, in particular never resets a password changed via
// PATCH /users/me. Any inconsistency stops the application.
@Component
@Order(0)
@EnableConfigurationProperties(SuperAdminProperties.class)
public class SuperAdminInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(SuperAdminInitializer.class);

	private final SuperAdminProperties properties;

	private final UserDao userDao;

	private final PasswordHasher passwordHasher;

	public SuperAdminInitializer(SuperAdminProperties properties, UserDao userDao, PasswordHasher passwordHasher) {
		this.properties = properties;
		this.userDao = userDao;
		this.passwordHasher = passwordHasher;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		String configured = properties.username();
		if (configured == null || configured.isBlank()) {
			throw new IllegalStateException("store.super-admin.username (env STORE_SUPER_ADMIN_USERNAME) is not set");
		}
		String username = User.normalizeUsername(configured);
		Optional<User> superAdmin = userDao.findSuperAdmin();
		if (superAdmin.isPresent()) {
			if (!superAdmin.get().getUsername().equals(username)) {
				throw new IllegalStateException("The SUPER_ADMIN in the database (id " + superAdmin.get().getId()
						+ ") has a different username than store.super-admin.username");
			}
			log.info("SUPER_ADMIN present: id {}", superAdmin.get().getId());
			return;
		}
		if (userDao.existsByUsername(username)) {
			throw new IllegalStateException(
					"The configured SUPER_ADMIN username is taken by a non-SUPER_ADMIN user: cannot create the "
							+ "SUPER_ADMIN");
		}
		User user = new User(
				require(properties.name(), "store.super-admin.name (env STORE_SUPER_ADMIN_NAME)"),
				require(properties.surname(), "store.super-admin.surname (env STORE_SUPER_ADMIN_SURNAME)"),
				username,
				passwordHasher.hash(require(properties.password(),
						"store.super-admin.password (env STORE_SUPER_ADMIN_PASSWORD)")),
				Role.SUPER_ADMIN,
				null);
		userDao.save(user);
		log.info("SUPER_ADMIN created: id {}", user.getId());
	}

	private static String require(String value, String property) {
		if (value == null || value.isBlank()) {
			throw new IllegalStateException("No SUPER_ADMIN exists yet and " + property + " is not set");
		}
		return value;
	}

}
