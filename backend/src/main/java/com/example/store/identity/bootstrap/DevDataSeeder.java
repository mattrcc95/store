package com.example.store.identity.bootstrap;

import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.user.Role;
import com.example.store.identity.organization.Organization;
import com.example.store.identity.organization.OrganizationDao;
import com.example.store.identity.user.PasswordHasher;
import com.example.store.identity.user.User;
import com.example.store.identity.user.UserDao;

// Local development only (profile "local"): fills an empty database with 5 organizations, each with
// 1 ADMIN and 3 REGULAR users, all sharing the password store.dev-seed.password. Usernames are
// "firstname.lastname". Does nothing once any organization exists.
@Component
@Profile("local")
@Order(1)
public class DevDataSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

	// Per organization: the ADMIN first, then the REGULARs.
	private static final List<List<String>> MEMBERS = List.of(
			List.of("Olivia Bennett", "James Carter", "Emily Hughes", "Daniel Foster"),
			List.of("William Hayes", "Sophie Turner", "Henry Walsh", "Grace Mitchell"),
			List.of("Charlotte Reed", "Thomas Barker", "Lucy Palmer", "Jack Spencer"),
			List.of("George Ellis", "Amelia Clarke", "Oliver Grant", "Hannah Price"),
			List.of("Isabella Morgan", "Samuel Brooks", "Chloe Ward", "Benjamin Shaw"));

	private final OrganizationDao organizationDao;

	private final UserDao userDao;

	private final PasswordHasher passwordHasher;

	private final String password;

	public DevDataSeeder(
			OrganizationDao organizationDao,
			UserDao userDao,
			PasswordHasher passwordHasher,
			@Value("${store.dev-seed.password:}") String password
	) {
		this.organizationDao = organizationDao;
		this.userDao = userDao;
		this.passwordHasher = passwordHasher;
		this.password = password;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (organizationDao.count() > 0) {
			log.info("Dev seed skipped: organizations already exist");
			return;
		}
		if (password.isBlank()) {
			throw new IllegalStateException("store.dev-seed.password must be set to seed the local database");
		}
		for (int i = 0; i < MEMBERS.size(); i++) {
			Organization organization = organizationDao.save(new Organization("organization_" + (i + 1)));
			List<String> members = MEMBERS.get(i);
			for (int j = 0; j < members.size(); j++) {
				String[] fullName = members.get(j).split(" ");
				String username = (fullName[0] + "." + fullName[1]).toLowerCase(Locale.ROOT);
				userDao.save(new User(fullName[0], fullName[1], username, passwordHasher.hash(password),
						j == 0 ? Role.ADMIN : Role.REGULAR, organization));
			}
		}
		log.info("Dev seed: created {} organizations and {} users", MEMBERS.size(),
				MEMBERS.stream().mapToInt(List::size).sum());
	}

}
