package com.example.store.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import tools.jackson.databind.exc.InvalidNullException;

import com.example.store.user.InvalidPasswordException;
import com.example.store.user.UserNotFoundException;
import com.example.store.user.UsernameAlreadyTakenException;

// Turns exceptions into RFC 9457 problem+json responses.
@RestControllerAdvice
public class ApiExceptionHandler {

	static final String NOT_NULL_MESSAGE = "it must not be null";

	// Fixed English messages per constraint, so responses don't depend on the JVM/system locale
	// (Hibernate Validator's default messages are localized). Unmapped constraints fall back to the default.
	private static final Map<String, String> CONSTRAINT_MESSAGES = Map.of(
			"NotNull", NOT_NULL_MESSAGE);

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail handleInvalidBody(MethodArgumentNotValidException ex) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			errors.putIfAbsent(error.getField(), messageFor(error));
		}
		return validationProblem(errors);
	}

	// A field sent as explicit null where @JsonSetter(nulls = FAIL) forbids it (partial update).
	@ExceptionHandler(HttpMessageNotReadableException.class)
	ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex) {
		if (ex.getCause() instanceof InvalidNullException nullEx) {
			String field = nullEx.getPath().isEmpty() ? "body" : nullEx.getPath().get(0).getPropertyName();
			return validationProblem(Map.of(field, NOT_NULL_MESSAGE));
		}
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed JSON request body");
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				"Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'");
	}

	@ExceptionHandler(UserNotFoundException.class)
	ProblemDetail handleNotFound(UserNotFoundException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(UsernameAlreadyTakenException.class)
	ProblemDetail handleUsernameTaken(UsernameAlreadyTakenException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(InvalidPasswordException.class)
	ProblemDetail handleInvalidPassword(InvalidPasswordException ex) {
		return validationProblem(Map.of("password", ex.getMessage()));
	}

	private static String messageFor(FieldError error) {
		return CONSTRAINT_MESSAGES.getOrDefault(error.getCode(), String.valueOf(error.getDefaultMessage()));
	}

	private static ProblemDetail validationProblem(Map<String, String> errors) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
		problem.setProperty("errors", errors);
		return problem;
	}

}
