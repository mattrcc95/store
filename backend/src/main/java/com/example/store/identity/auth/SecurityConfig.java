package com.example.store.identity.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

// Stateless JWT authentication: POST /auth/login issues an HS256-signed token, every other request must carry
// it as "Authorization: Bearer <token>". No HTTP session, no cookies, hence no CSRF protection needed.
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ JwtProperties.class, SecurityProperties.class })
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			UserJwtAuthenticationConverter jwtConverter,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver,
			SecurityProperties properties
	) throws Exception {
		// Tokens are bearer credentials: anyone who sees one can use it. With require-https, plain-HTTP requests
		// are redirected; behind a TLS-terminating proxy the scheme comes from X-Forwarded-Proto
		// (server.forward-headers-strategy=native). HTTPS responses also carry HSTS (Spring Security default).
		if (properties.requireHttps()) {
			http.redirectToHttps(Customizer.withDefaults());
		}
		// Security failures happen in the filter chain, before any controller: hand them to the MVC exception
		// resolvers so ApiExceptionHandler renders them as ProblemDetail like every other error. The bearer
		// entry point first adds the standard "WWW-Authenticate: Bearer ..." header.
		BearerTokenAuthenticationEntryPoint bearerHeader = new BearerTokenAuthenticationEntryPoint();
		AuthenticationEntryPoint unauthorized = (request, response, ex) -> {
			bearerHeader.commence(request, response, ex);
			resolver.resolveException(request, response, null, ex);
		};
		AccessDeniedHandler forbidden = (request, response, ex) -> resolver.resolveException(request, response, null, ex);

		String superAdmin = "SUPER_ADMIN";
		String admin = "ADMIN";
		// @formatter:off
		http
			.cors(Customizer.withDefaults())
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			// Role-level gates only (first match wins); which users an ADMIN may act on is UserAccessPolicy's job.
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.POST, "/auth/login", "/auth/password-reset").permitAll()
				.requestMatchers("/error").permitAll()
				.requestMatchers("/organizations", "/organizations/**").hasRole(superAdmin)
				.requestMatchers("/users/me").authenticated()
				.requestMatchers(HttpMethod.POST, "/users", "/users/*/password-reset").hasAnyRole(superAdmin, admin)
				.requestMatchers(HttpMethod.GET, "/users", "/users/*").hasAnyRole(superAdmin, admin)
				.requestMatchers(HttpMethod.DELETE, "/users/*").hasAnyRole(superAdmin, admin)
				// The catalog is for the store client; the SUPER_ADMIN has no organization to sell for.
				// Only ADMINs change it.
				.requestMatchers(HttpMethod.POST, "/articles").hasRole(admin)
				.requestMatchers(HttpMethod.PATCH, "/articles/*").hasRole(admin)
				.requestMatchers(HttpMethod.DELETE, "/articles/*").hasRole(admin)
				.requestMatchers("/articles", "/articles/**").hasAnyRole(admin, "REGULAR")
				// Selling needs an organization: not the SUPER_ADMIN.
				.requestMatchers(HttpMethod.POST, "/sales").hasAnyRole(admin, "REGULAR")
				.anyRequest().authenticated())
			.oauth2ResourceServer(oauth2 -> oauth2
				.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter))
				.authenticationEntryPoint(unauthorized)
				.accessDeniedHandler(forbidden))
			.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(unauthorized)
				.accessDeniedHandler(forbidden));
		// @formatter:on
		return http.build();
	}

	// Browser front-ends on the configured origins may call the API (preflight answered before authentication).
	// No credentials mode: auth travels in the Authorization header, not in cookies.
	@Bean
	CorsConfigurationSource corsConfigurationSource(SecurityProperties properties) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(properties.corsAllowedOrigins());
		cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
		cors.setExposedHeaders(List.of(HttpHeaders.LOCATION, HttpHeaders.WWW_AUTHENTICATE));
		cors.setMaxAge(Duration.ofHours(1));
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", cors);
		return source;
	}

	// BCrypt by default; hashes are stored with an "{bcrypt}" prefix so the algorithm can be changed later
	// without invalidating existing passwords.
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	@Bean
	JwtEncoder jwtEncoder(JwtProperties properties) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey(properties)));
	}

	// Checks signature (HS256 only), expiry (mandatory) and issuer. No clock skew: the same server issues and
	// checks tokens.
	@Bean
	JwtDecoder jwtDecoder(JwtProperties properties) {
		// @formatter:off
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey(properties))
			.macAlgorithm(MacAlgorithm.HS256)
			.build();
		// @formatter:on
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
				new JwtTimestampValidator(Duration.ZERO),
				new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull),
				new JwtIssuerValidator(properties.issuer())));
		return decoder;
	}

	private static SecretKey secretKey(JwtProperties properties) {
		return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

}
