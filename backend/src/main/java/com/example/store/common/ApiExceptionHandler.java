package com.example.store.common;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import tools.jackson.databind.exc.InvalidNullException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

// Turns exceptions into RFC 9457 problem+json responses. Also renders the security failures (401/403)
// raised in the filter chain, which SecurityConfig forwards here.
// Client mistakes are answered without logging; what points at a bug or a broken workflow is logged as ERROR
// with the request and the caller's id (no personal data).
@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	static final String NOT_NULL_MESSAGE = "it must not be null";

	// Fixed English messages per constraint, so responses don't depend on the JVM/system locale
	// (Hibernate Validator's default messages are localized). Other constraints must carry their own English
	// message (message = "..."); one that has neither falls back to the default message and is logged as an error.
	private static final Map<String, String> CONSTRAINT_MESSAGES = Map.of(
			"NotNull", NOT_NULL_MESSAGE,
			"NotBlank", "it must not be blank",
			"NotEmpty", "it must not be empty");

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ProblemDetail> handleApi(ApiException ex) {
		ProblemDetail problem = ex.getField() != null
				? validationProblem(Map.of(ex.getField(), ex.getMessage()))
				: ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
		ResponseEntity.BodyBuilder response = ResponseEntity.status(problem.getStatus());
		if (ex.getRetryAfterSeconds() != null) {
			response.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()));
		}
		return response.body(problem);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail handleInvalidBody(MethodArgumentNotValidException ex) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			String message = CONSTRAINT_MESSAGES.getOrDefault(error.getCode(), ownMessage(error));
			if (message == null) {
				log.error("No fixed message for constraint {} (field {}): the localized default is returned",
						error.getCode(), error.getField());
				message = String.valueOf(error.getDefaultMessage());
			}
			errors.putIfAbsent(error.getField(), message);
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

	// Meant for a unique/foreign key constraint hit by a concurrent request after the service's own checks passed
	// (e.g. two simultaneous creates with the same username). Any other constraint violation is a bug the
	// same answer would hide: always logged as an error.
	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
		log.error("Constraint violation on {}: answered 409", describe(request), ex);
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"The request conflicts with the current data (concurrent modification?): retry");
	}

	// Everything else. Spring MVC's own errors (404 unknown path, 405 method not allowed, missing parameter, ...)
	// keep their status and headers; anything left is unexpected (database down, a bug): logged with its stack
	// trace and answered with a 500 that reveals nothing internal.
	@ExceptionHandler(Exception.class)
	ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
		if (ex instanceof ErrorResponse errorResponse) {
			return ResponseEntity.status(errorResponse.getStatusCode())
					.headers(errorResponse.getHeaders())
					.body(errorResponse.getBody());
		}
		log.error("Unexpected error on {}", describe(request), ex);
		return ResponseEntity.internalServerError()
				.body(ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
						"Unexpected error: the request could not be completed"));
	}

	// The message written on the constraint itself (@Min(message = "...")), already fixed English; null when the
	// constraint uses its default, localized one ("{jakarta.validation...}").
	private static String ownMessage(FieldError error) {
		if (!error.contains(ConstraintViolation.class)) {
			return null;
		}
		String template = error.unwrap(ConstraintViolation.class).getMessageTemplate();
		return template.startsWith("{") ? null : template;
	}

	private static ProblemDetail validationProblem(Map<String, String> errors) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
		problem.setProperty("errors", errors);
		return problem;
	}

	// "POST /sales (user <id>)": the operation and who asked, by id only (the token subject).
	private static String describe(HttpServletRequest request) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		String caller = authentication != null && authentication.getCredentials() instanceof Jwt jwt
				? "user " + jwt.getSubject()
				: "anonymous";
		return request.getMethod() + " " + request.getRequestURI() + " (" + caller + ")";
	}

}
