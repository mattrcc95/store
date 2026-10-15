package com.example.store.identity.auth;

import java.util.List;
import java.util.UUID;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import com.example.store.identity.user.User;
import com.example.store.identity.user.UserDao;

// Runs on every authenticated request, after Spring Security has checked the token's signature, issuer and
// expiry. Re-loads the user, so that:
//  * a deleted user (or a user of a deleted organization) is cut off immediately, not when the token expires;
//  * a password change revokes older tokens (the token's "ver" no longer matches token_version);
//  * role and organization always come from the database, never from (possibly stale) token claims.
// Costs one primary-key lookup per request. The resulting principal (an AuthenticatedUser) is what controllers
// receive with @AuthenticationPrincipal; the only authority is the role (ROLE_SUPER_ADMIN, ROLE_ADMIN, ...).
@Component
public class UserJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final UserDao userDao;

	public UserJwtAuthenticationConverter(UserDao userDao) {
		this.userDao = userDao;
	}

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		User user = userDao.findById(parseSubject(jwt)).orElseThrow(() -> invalid("user no longer exists"));
		if (!(jwt.getClaims().get(TokenService.CLAIM_TOKEN_VERSION) instanceof Number version)
				|| version.longValue() != user.getTokenVersion()) {
			throw invalid("token has been revoked");
		}
		return UsernamePasswordAuthenticationToken.authenticated(AuthenticatedUser.from(user), jwt,
				List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
	}

	private static UUID parseSubject(Jwt jwt) {
		try {
			return UUID.fromString(jwt.getSubject());
		}
		catch (IllegalArgumentException | NullPointerException ex) {
			throw invalid("invalid subject");
		}
	}

	private static InvalidBearerTokenException invalid(String reason) {
		return new InvalidBearerTokenException("Invalid access token: " + reason);
	}

}
