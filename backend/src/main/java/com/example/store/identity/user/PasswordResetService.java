package com.example.store.identity.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.auth.PasswordResetRequest;
import com.example.store.api.user.PasswordResetLinkResponse;
import com.example.store.common.AfterCommit;
import com.example.store.common.ApiException;
import com.example.store.identity.auth.AuthenticatedUser;

// Forgotten passwords (users have no email): whoever may delete a user (UserAccessPolicy.canDelete: the
// SUPER_ADMIN for anyone but themselves, an ADMIN for the REGULARs of their organization) creates a one-time
// link and hands it over; the user opens it and sets a new password. The manager never knows the password.
// The link's secret is 256 random bits, shown once and stored only as its SHA-256. Logs: ids only, never the
// secret.
@Service
@Transactional
public class PasswordResetService {

	static final Duration LINK_VALIDITY = Duration.ofHours(3);

	private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

	private static final SecureRandom RANDOM = new SecureRandom();

	private final UserDao userDao;

	private final PasswordResetLinkDao linkDao;

	private final PasswordHasher passwordHasher;

	private final UserAccessPolicy accessPolicy;

	public PasswordResetService(
			UserDao userDao,
			PasswordResetLinkDao linkDao,
			PasswordHasher passwordHasher,
			UserAccessPolicy accessPolicy
	) {
		this.userDao = userDao;
		this.linkDao = linkDao;
		this.passwordHasher = passwordHasher;
		this.accessPolicy = accessPolicy;
	}

	// Replaces the user's previous link, if any: only the newest one works.
	public PasswordResetLinkResponse createLink(AuthenticatedUser actor, UUID userId) {
		log.info("Password reset link creation started: user {}, by {}", userId, actor.id());
		try {
			User user = userDao.getById(userId);
			if (!accessPolicy.canView(actor, user)) {
				throw ApiException.notFound("User", userId);
			}
			if (!accessPolicy.canDelete(actor, user)) {
				throw ApiException.forbidden("You cannot reset your own password: change it on your profile page");
			}
			String token = newToken();
			Instant now = Instant.now();
			Instant expiresAt = now.plus(LINK_VALIDITY);
			linkDao.deleteAllOf(userId);
			linkDao.save(new PasswordResetLink(user, sha256(token), now, expiresAt));
			AfterCommit.run(() -> log.info("Password reset link created: user {}, by {}, valid until {}", userId,
					actor.id(), expiresAt));
			return new PasswordResetLinkResponse(token, expiresAt);
		}
		catch (ApiException ex) {
			log.warn("Password reset link creation rejected: user {}, by {}, {}", userId, actor.id(),
					ex.logSummary());
			throw ex;
		}
	}

	// Unknown, expired and used links get the same answer. A password the policy refuses (400 on "password")
	// leaves the link usable. Success revokes every session of the user (token version) and uses up the link.
	public void resetPassword(PasswordResetRequest request) {
		log.info("Password reset started");
		try {
			PasswordResetLink link = linkDao.findByTokenHash(sha256(request.token()))
					.filter(found -> !found.isExpired(Instant.now()))
					.orElseThrow(() -> ApiException.invalidField("token",
							"the link is invalid, expired or already used: ask for a new one"));
			User user = link.getUser();
			UUID userId = user.getId();
			user.changePassword(passwordHasher.hash(request.password()));
			linkDao.delete(link);
			AfterCommit.run(() -> log.info("Password reset completed: user {} (all sessions revoked)", userId));
		}
		catch (ApiException ex) {
			log.warn("Password reset rejected: {}", ex.logSummary());
			throw ex;
		}
	}

	private static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	static String sha256(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is always available", ex);
		}
	}

}
