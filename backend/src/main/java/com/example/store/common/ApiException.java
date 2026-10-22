package com.example.store.common;

import org.springframework.http.HttpStatus;

// Every business error, rendered by ApiExceptionHandler as a ProblemDetail with this status.
// With a field it is a 400 rendered like a Bean Validation failure ("errors": {field: message}).
// With retryAfterSeconds (429) the response also carries a Retry-After header.
public class ApiException extends RuntimeException {

	private final HttpStatus status;

	private final String field;

	private final Long retryAfterSeconds;

	private ApiException(HttpStatus status, String field, String message) {
		this(status, field, message, null);
	}

	private ApiException(HttpStatus status, String field, String message, Long retryAfterSeconds) {
		super(message);
		this.status = status;
		this.field = field;
		this.retryAfterSeconds = retryAfterSeconds;
	}

	public static ApiException invalidField(String field, String message) {
		return new ApiException(HttpStatus.BAD_REQUEST, field, message);
	}

	public static ApiException unauthorized(String message) {
		return new ApiException(HttpStatus.UNAUTHORIZED, null, message);
	}

	public static ApiException forbidden(String message) {
		return new ApiException(HttpStatus.FORBIDDEN, null, message);
	}

	public static ApiException notFound(String entity, Object id) {
		return new ApiException(HttpStatus.NOT_FOUND, null, entity + " " + id + " not found");
	}

	public static ApiException conflict(String message) {
		return new ApiException(HttpStatus.CONFLICT, null, message);
	}

	public static ApiException tooManyRequests(String message, long retryAfterSeconds) {
		return new ApiException(HttpStatus.TOO_MANY_REQUESTS, null, message, retryAfterSeconds);
	}

	public HttpStatus getStatus() {
		return status;
	}

	public Long getRetryAfterSeconds() {
		return retryAfterSeconds;
	}

	public String getField() {
		return field;
	}

	// For log lines: status and field only, never the message, which may quote user input (e.g. a username).
	public String logSummary() {
		return status.value() + " " + status.name() + (field != null ? " on " + field : "");
	}

}
