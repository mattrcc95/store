package com.example.store.identity.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.example.store.common.ApiException;

// Slows down password guessing on POST /auth/login. Failed logins are counted in 15-minute windows:
//  - per (IP, username): 5 failures lock that pair, so guessing one account from one place stops, while the
//    real user, from anywhere else, can still log in (no lockout of somebody else's account);
//  - per IP: 30 failures lock the IP for every username (guessing many accounts from one place).
// A locked attempt is refused with 429 and Retry-After before the password is even checked. A successful
// login clears its pair. Counters live in memory: right for the single backend instance, reset on restart.
@Component
public class LoginRateLimiter {

	static final int MAX_FAILURES_PER_IP_AND_USERNAME = 5;

	static final int MAX_FAILURES_PER_IP = 30;

	static final Duration WINDOW = Duration.ofMinutes(15);

	// Above this many tracked keys, expired windows are dropped (bounded memory under a flood of usernames).
	private static final int CLEANUP_THRESHOLD = 10_000;

	private final Clock clock;

	private final Map<String, Window> windows = new ConcurrentHashMap<>();

	@Autowired
	public LoginRateLimiter() {
		this(Clock.systemUTC());
	}

	LoginRateLimiter(Clock clock) {
		this.clock = clock;
	}

	// Throws 429 when the pair or the IP is locked. username: as normalized for lookups.
	public void check(String ip, String username) {
		Instant now = clock.instant();
		Duration wait = max(lockedFor(pairKey(ip, username), MAX_FAILURES_PER_IP_AND_USERNAME, now),
				lockedFor(ipKey(ip), MAX_FAILURES_PER_IP, now));
		if (!wait.isZero()) {
			// rounded up: a client waiting exactly this long is never refused again
			long seconds = Math.max(1, (wait.toMillis() + 999) / 1000);
			throw ApiException.tooManyRequests("Too many failed login attempts: try again in "
					+ Math.max(1, (seconds + 59) / 60) + " minute(s)", seconds);
		}
	}

	public void recordFailure(String ip, String username) {
		Instant now = clock.instant();
		if (windows.size() > CLEANUP_THRESHOLD) {
			windows.values().removeIf(window -> window.expired(now));
		}
		increment(pairKey(ip, username), now);
		increment(ipKey(ip), now);
	}

	public void recordSuccess(String ip, String username) {
		windows.remove(pairKey(ip, username));
	}

	// Tests start from a clean slate (the counters outlive a test otherwise).
	public void clear() {
		windows.clear();
	}

	private void increment(String key, Instant now) {
		windows.compute(key, (k, window) -> window == null || window.expired(now)
				? new Window(now, 1)
				: new Window(window.start(), window.failures() + 1));
	}

	private Duration lockedFor(String key, int maxFailures, Instant now) {
		Window window = windows.get(key);
		if (window == null || window.expired(now) || window.failures() < maxFailures) {
			return Duration.ZERO;
		}
		return Duration.between(now, window.start().plus(WINDOW));
	}

	private static Duration max(Duration a, Duration b) {
		return a.compareTo(b) >= 0 ? a : b;
	}

	private static String pairKey(String ip, String username) {
		return "pair:" + ip + "|" + username;
	}

	private static String ipKey(String ip) {
		return "ip:" + ip;
	}

	private record Window(Instant start, int failures) {

		boolean expired(Instant now) {
			return !now.isBefore(start.plus(WINDOW));
		}

	}

}
