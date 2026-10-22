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

	// Only what the server checks: iss/iat/exp, the subject (the user id, which never changes) and the token
	// version. Role, organization, username are deliberately absent: the server always reads them from the
	// database, so a claim could only tempt someone to trust it, and a JWT is readable by whoever holds it
	// (signed, not encrypted). Clients get them from GET /users/me.
	public String issue(User user) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(properties.issuer())
				.issuedAt(now)
				.expiresAt(now.plus(properties.ttl()))
				.subject(user.getId().toString())
				.claim(CLAIM_TOKEN_VERSION, user.getTokenVersion())
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

	public long ttlSeconds() {
		return properties.ttl().toSeconds();
	}

}
