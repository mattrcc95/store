package com.example.store.identity.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(OutputCaptureExtension.class)
class SecuritySettingsCheckTests {

	@Test
	void developmentDefaultsAreWarnedOutsideLocalAndTest(CapturedOutput output) {
		check(new SecurityProperties(List.of(), false, null), new MockEnvironment());

		assertThat(output).contains("WARN").contains("STORE_REQUIRE_HTTPS is not true")
				.contains("STORE_CORS_ALLOWED_ORIGINS is empty");
	}

	@Test
	void deploymentSettingsAreNotWarned(CapturedOutput output) {
		check(new SecurityProperties(List.of("https://client.example"), true, null), new MockEnvironment());

		assertThat(output).doesNotContain("STORE_REQUIRE_HTTPS", "STORE_CORS_ALLOWED_ORIGINS");
	}

	@Test
	void localDevelopmentIsNotWarned(CapturedOutput output) {
		MockEnvironment local = new MockEnvironment();
		local.setActiveProfiles("local");

		check(new SecurityProperties(List.of(), false, null), local);

		assertThat(output).doesNotContain("STORE_REQUIRE_HTTPS", "STORE_CORS_ALLOWED_ORIGINS");
	}

	private static void check(SecurityProperties properties, MockEnvironment environment) {
		new SecuritySettingsCheck(properties, environment).warnAboutDevelopmentDefaults();
	}

}
