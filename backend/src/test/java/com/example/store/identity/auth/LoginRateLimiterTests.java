package com.example.store.identity.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.example.store.common.ApiException;

// The 15-minute windows, with a clock the test moves forward.
class LoginRateLimiterTests {

	private final MovableClock clock = new MovableClock();

	private final LoginRateLimiter limiter = new LoginRateLimiter(clock);

	@Test
	void aLockEndsWhenItsWindowDoes() {
		failures(5);
		assertThatThrownBy(() -> limiter.check("ip", "olivia")).isInstanceOf(ApiException.class);

		clock.advance(Duration.ofMinutes(14));
		assertThatThrownBy(() -> limiter.check("ip", "olivia"))
				.satisfies(ex -> assertThat(((ApiException) ex).getRetryAfterSeconds()).isEqualTo(60));

		clock.advance(Duration.ofMinutes(1));
		assertThatCode(() -> limiter.check("ip", "olivia")).doesNotThrowAnyException();
	}

	// The window starts at the first failure: old failures don't keep counting forever.
	@Test
	void failuresSpreadOverMoreThanAWindowNeverLock() {
		failures(4);
		clock.advance(Duration.ofMinutes(16));
		failures(4);

		assertThatCode(() -> limiter.check("ip", "olivia")).doesNotThrowAnyException();
	}

	private void failures(int count) {
		for (int i = 0; i < count; i++) {
			limiter.recordFailure("ip", "olivia");
		}
	}

	private static final class MovableClock extends Clock {

		private Instant now = Instant.parse("2026-10-22T10:00:00Z");

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}

	}

}
