package com.example.store.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import tools.jackson.databind.exc.InvalidNullException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

// Turns exceptions into RFC 9457 problem+json responses. Also renders the security failures (401/403)
// raised in the filter chain, which SecurityConfig forwards here.
@RestControllerAdvice
public class ApiExceptionHandler {

	static final String NOT_NULL_MESSAGE = "it must not be null";

	// Fixed English messages per constraint, so responses don't depend on the JVM/system locale
	// (Hibernate Validator's default messages are localized). Unmapped constraints fall back to the default.
	private static final Map<String, String> CONSTRAINT_MESSAGES = Map.of(
			"NotNull", NOT_NULL_MESSAGE,
			"NotBlank", "it must not be blank",
			"NotEmpty", "it must not be empty");

	@ExceptionHandler(ApiException.class)
	ProblemDetail handleApi(ApiException ex) {
		return ex.getField() != null
				? validationProblem(Map.of(ex.getField(), ex.getMessage()))
				: ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail handleInvalidBody(MethodArgumentNotValidException ex) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			errors.putIfAbsent(error.getField(),
					CONSTRAINT_MESSAGES.getOrDefault(error.getCode(), String.valueOf(error.getDefaultMessage())));
		}
		return validationProblem(errors);
	}

	// A field sent as explicit null where @JsonSetter(nulls = FAIL) forbids it (partial update), or a field
	// the payload doesn't have (spring.jackson.deserialization.fail-on-unknown-properties=true), e.g. "role".
	@ExceptionHandler(HttpMessageNotReadableException.class)
	ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex) {
		if (ex.getCause() instanceof InvalidNullException nullEx) {
			String field = nullEx.getPath().isEmpty() ? "body" : nullEx.getPath().get(0).getPropertyName();
			return validationProblem(Map.of(field, NOT_NULL_MESSAGE));
		}
		if (ex.getCause() instanceof UnrecognizedPropertyException unknownEx) {
			return validationProblem(Map.of(unknownEx.getPropertyName(), "it is not a recognized field"));
		}
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed JSON request body");
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				"Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'");
	}

	// No token, or a token that is malformed, expired, badly signed or revoked.
	@ExceptionHandler(AuthenticationException.class)
	ProblemDetail handleUnauthenticated(AuthenticationException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex instanceof OAuth2AuthenticationException
				? "Invalid or expired access token"
				: "Authentication required: send 'Authorization: Bearer <token>' (POST /auth/login)");
	}

	@ExceptionHandler(AccessDeniedException.class)
	ProblemDetail handleAccessDenied(AccessDeniedException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "You are not allowed to perform this operation");
	}

	// A unique/foreign key constraint hit by a concurrent request after the service's own checks passed
	// (e.g. two simultaneous creates with the same username).
	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"The request conflicts with the current data (concurrent modification?): retry");
	}

	private static ProblemDetail validationProblem(Map<String, String> errors) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
		problem.setProperty("errors", errors);
		return problem;
	}

}
