package com.example.store.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;

// The fallbacks that point at a bug or a broken workflow are logged as ERROR; Spring MVC's own errors keep their
// status and say nothing in the log.
@ExtendWith(OutputCaptureExtension.class)
class ApiExceptionHandlerTests {

	private final ApiExceptionHandler handler = new ApiExceptionHandler();

	private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/sales");

	@Test
	void unexpectedErrorIsLoggedAndAnsweredWithAGeneric500(CapturedOutput output) {
		ResponseEntity<ProblemDetail> response = handler.handleUnexpected(new IllegalStateException("boom"), request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
		assertThat(response.getBody().getDetail()).isEqualTo("Unexpected error: the request could not be completed");
		assertThat(output).contains("ERROR").contains("Unexpected error on POST /sales (anonymous)")
				.contains("java.lang.IllegalStateException: boom");
	}

	@Test
	void springMvcErrorsKeepTheirStatusAndHeadersWithoutLogging(CapturedOutput output) {
		ResponseEntity<ProblemDetail> response = handler.handleUnexpected(
				new HttpRequestMethodNotSupportedException("DELETE", List.of("GET", "PATCH")), request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
		assertThat(response.getHeaders().getFirst(HttpHeaders.ALLOW)).contains("GET");
		assertThat(output).doesNotContain("ERROR");
	}

	@Test
	void constraintViolationIsLoggedAndStillA409(CapturedOutput output) {
		ProblemDetail problem = handler.handleDataIntegrity(new DataIntegrityViolationException("duplicate key"),
				request);

		assertThat(problem.getStatus()).isEqualTo(409);
		assertThat(output).contains("ERROR").contains("Constraint violation on POST /sales (anonymous): answered 409")
				.contains("duplicate key");
	}

}
