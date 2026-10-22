package com.example.store.identity.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.store.IntegrationTestSupport;
import com.example.store.api.user.Role;
import com.example.store.identity.user.PasswordHasher;
import com.example.store.identity.user.User;
import com.example.store.identity.user.UserDao;

class SuperAdminInitializerTests extends IntegrationTestSupport {

	@Autowired
	SuperAdminInitializer initializer;

	@Autowired
	UserDao userDao;

	@Autowired
	PasswordHasher passwordHasher;

	// Some tests remove the SUPER_ADMIN: the real initializer recreates it for the other test classes.
	@AfterEach
	void restoreSuperAdmin() {
		userRepository.findByUsername(SUPER_ADMIN_USERNAME).filter(user -> user.getRole() != Role.SUPER_ADMIN)
				.ifPresent(userRepository::delete);
		initializer.run(null);
	}

	private SuperAdminInitializer initializerWith(String username, String password) {
		return new SuperAdminInitializer(new SuperAdminProperties(username, password, "Fresh", "Admin"), userDao,
				passwordHasher);
	}

	@Test
	void superAdminIsCreatedAtStartup() {
		User superAdmin = superAdmin();

		assertThat(superAdmin.getUsername()).isEqualTo(SUPER_ADMIN_USERNAME);
		assertThat(superAdmin.getOrganization()).isNull();
		assertThat(passwordEncoder.matches(SUPER_ADMIN_PASSWORD, superAdmin.getPasswordHash())).isTrue();
	}

	@Test
	void existingSuperAdminIsLeftUntouched() {
		User superAdmin = superAdmin();
		superAdmin.changePassword(passwordEncoder.encode("changed-later"));
		userRepository.save(superAdmin);

		initializerWith(SUPER_ADMIN_USERNAME, "another-password").run(null);

		assertThat(userRepository.count()).as("no new user").isEqualTo(1);
		assertThat(passwordEncoder.matches("changed-later", superAdmin().getPasswordHash())).isTrue();
	}

	// The message names the user by id: usernames stay out of the logs.
	@Test
	void differentConfiguredUsernameStopsStartup() {
		assertThatThrownBy(() -> initializerWith("someone.else", "long-enough-password").run(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(superAdmin().getId().toString())
				.hasMessageNotContaining(SUPER_ADMIN_USERNAME)
				.hasMessageNotContaining("someone.else");
	}

	@Test
	void missingUsernameStopsStartup() {
		assertThatThrownBy(() -> initializerWith(null, "long-enough-password").run(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("STORE_SUPER_ADMIN_USERNAME");
		assertThatThrownBy(() -> initializerWith(" ", "long-enough-password").run(null))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void missingPasswordStopsStartupWhenSuperAdminMustBeCreated() {
		userRepository.delete(superAdmin());

		assertThatThrownBy(() -> initializerWith(SUPER_ADMIN_USERNAME, null).run(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("STORE_SUPER_ADMIN_PASSWORD");
		assertThatThrownBy(() -> initializerWith(SUPER_ADMIN_USERNAME, " ").run(null))
				.isInstanceOf(IllegalStateException.class);
		assertThat(userRepository.findByRole(Role.SUPER_ADMIN)).isEmpty();
	}

	@Test
	void createsSuperAdminWhenMissing() {
		userRepository.delete(superAdmin());

		initializerWith(SUPER_ADMIN_USERNAME, "fresh-password").run(null);

		User superAdmin = superAdmin();
		assertThat(superAdmin.getName()).isEqualTo("Fresh");
		assertThat(passwordEncoder.matches("fresh-password", superAdmin.getPasswordHash())).isTrue();
		userRepository.delete(superAdmin);
	}

	@Test
	void usernameTakenByNormalUserStopsStartup() {
		userRepository.delete(superAdmin());
		regular(organization("organization_1"), SUPER_ADMIN_USERNAME);

		assertThatThrownBy(() -> initializerWith(SUPER_ADMIN_USERNAME, "long-enough-password").run(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("non-SUPER_ADMIN");
	}

}
