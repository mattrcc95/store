package com.example.store.identity.auth;

import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.example.store.identity.user.User;

// Issues the signed access tokens. They are verified by Spring Security's resource server (see SecurityConfig).
@Service
public class TokenService {

	// Must match the user's current token_version, otherwise the token is rejected (password changed since).
	static final String CLAIM_TOKEN_VERSION = "ver";

	private final JwtEncoder jwtEncoder;

	private final JwtProperties properties;

	public TokenService(JwtEncoder jwtEncoder, JwtProperties properties) {
		this.jwtEncoder = jwtEncoder;
		this.properties = properties;
	}

	// The subject is the user id, which never changes. username/role/organizationId are informational for
	// clients only: the server always re-reads the user from the database.
	public String issue(User user) {
		Instant now = Instant.now();
		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
				.issuer(properties.issuer())
				.issuedAt(now)
				.expiresAt(now.plus(properties.ttl()))
				.subject(user.getId().toString())
				.claim("username", user.getUsername())
				.claim("role", user.getRole().name())
				.claim(CLAIM_TOKEN_VERSION, user.getTokenVersion());
		if (user.getOrganizationId() != null) {
			claims.claim("organizationId", user.getOrganizationId().toString());
		}
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
	}

	public long ttlSeconds() {
		return properties.ttl().toSeconds();
	}

}
