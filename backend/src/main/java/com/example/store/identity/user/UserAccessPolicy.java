package com.example.store.identity.user;

import java.util.Objects;

import org.springframework.stereotype.Component;

import com.example.store.api.user.Role;
import com.example.store.identity.auth.AuthenticatedUser;

// Per-target access rules. Role-level gates (e.g. REGULARs can't list users at all) live in SecurityConfig;
// this decides, for a caller allowed on the endpoint, which users they may act on.
@Component
public class UserAccessPolicy {

	// Users the caller may not see are answered with 404, so their existence isn't revealed.
	public boolean canView(AuthenticatedUser actor, User target) {
		return switch (actor.role()) {
			case SUPER_ADMIN -> true;
			case ADMIN -> target.getRole() == Role.REGULAR
					&& Objects.equals(target.getOrganizationId(), actor.organizationId());
			case REGULAR -> false;
		};
	}

	// Nobody deletes themselves; otherwise whoever can see a user can delete them (ADMINs only see REGULARs
	// of their organization). The "last ADMIN of an organization" rule is checked in UserService.
	public boolean canDelete(AuthenticatedUser actor, User target) {
		return canView(actor, target) && !target.getId().equals(actor.id());
	}

}
