package com.example.store.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.store.IntegrationTestSupport;
import com.example.store.organization.Organization;
import com.example.store.organization.OrganizationDao;
import com.example.store.user.PasswordHasher;
import com.example.store.user.Role;
import com.example.store.user.UserDao;

// The seeder only runs with the "local" profile; here it is instantiated directly.
class DevDataSeederTests extends IntegrationTestSupport {

	@Autowired
	OrganizationDao organizationDao;

	@Autowired
	UserDao userDao;

	@Autowired
	PasswordHasher passwordHasher;

	@Test
	void seedsFiveOrganizationsWithOneAdminAndThreeRegularsOnce() {
		DevDataSeeder seeder = new DevDataSeeder(organizationDao, userDao, passwordHasher, "dev-password");

		seeder.run(null);
		seeder.run(null);

		assertThat(organizationRepository.findAllByOrderByNameAsc()).extracting(Organization::getName)
				.containsExactly("organization_1", "organization_2", "organization_3", "organization_4",
						"organization_5");
		for (Organization organization : organizationRepository.findAll()) {
			assertThat(userDao.countByOrganizationAndRole(organization.getId(), Role.ADMIN)).isEqualTo(1);
			assertThat(userDao.countByOrganizationAndRole(organization.getId(), Role.REGULAR)).isEqualTo(3);
		}
		assertThat(userRepository.count()).isEqualTo(21);
		assertThat(userRepository.findByUsername("olivia.bennett").orElseThrow().getRole()).isEqualTo(Role.ADMIN);
		assertThat(passwordEncoder.matches("dev-password",
				userRepository.findByUsername("benjamin.shaw").orElseThrow().getPasswordHash())).isTrue();
	}

}
