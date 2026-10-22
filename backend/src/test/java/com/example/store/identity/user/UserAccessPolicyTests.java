package com.example.store.identity.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.store.api.user.Role;
import com.example.store.identity.auth.AuthenticatedUser;
import com.example.store.identity.organization.Organization;

class UserAccessPolicyTests {

	private final UserAccessPolicy policy = new UserAccessPolicy();

	private final Organization org1 = organization();

	private final Organization org2 = organization();

	private final User superAdmin = user(Role.SUPER_ADMIN, null);

	private final User admin1 = user(Role.ADMIN, org1);

	private final User otherAdmin1 = user(Role.ADMIN, org1);

	private final User regular1 = user(Role.REGULAR, org1);

	private final User otherRegular1 = user(Role.REGULAR, org1);

	private final User admin2 = user(Role.ADMIN, org2);

	private final User regular2 = user(Role.REGULAR, org2);

	@Test
	void superAdminSeesEverybodyAndDeletesEverybodyButHimself() {
		AuthenticatedUser actor = AuthenticatedUser.from(superAdmin);

		for (User target : new User[]{ admin1, regular1, admin2, regular2 }) {
			assertThat(policy.canView(actor, target)).isTrue();
			assertThat(policy.canDelete(actor, target)).isTrue();
		}
		assertThat(policy.canView(actor, superAdmin)).isTrue();
		assertThat(policy.canDelete(actor, superAdmin)).isFalse();
	}

	@Test
	void adminSeesAndDeletesOnlyRegularsOfOwnOrganization() {
		AuthenticatedUser actor = AuthenticatedUser.from(admin1);

		assertThat(policy.canView(actor, regular1)).isTrue();
		assertThat(policy.canDelete(actor, regular1)).isTrue();
		for (User target : new User[]{ superAdmin, admin1, otherAdmin1, admin2, regular2 }) {
			assertThat(policy.canView(actor, target)).isFalse();
			assertThat(policy.canDelete(actor, target)).isFalse();
		}
	}

	@Test
	void regularSeesAndDeletesNobody() {
		AuthenticatedUser actor = AuthenticatedUser.from(regular1);

		for (User target : new User[]{ superAdmin, admin1, regular1, otherRegular1, regular2 }) {
			assertThat(policy.canView(actor, target)).isFalse();
			assertThat(policy.canDelete(actor, target)).isFalse();
		}
	}

	private static Organization organization() {
		Organization organization = new Organization("org");
		ReflectionTestUtils.setField(organization, "id", UUID.randomUUID());
		return organization;
	}

	private static User user(Role role, Organization organization) {
		User user = new User("Name", "Surname", UUID.randomUUID().toString(), "hash", role, organization);
		ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
		return user;
	}

}
