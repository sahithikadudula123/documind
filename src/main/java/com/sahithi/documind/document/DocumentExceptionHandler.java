package com.sahithi.documind.document;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Maps ingestion failures to RFC 9457 problem responses. Spring MVC's own errors (missing part, too large) keep their standard problem details. */
@RestControllerAdvice
public class DocumentExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(InvalidDocumentException.class)
	ProblemDetail invalidDocument(InvalidDocumentException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
		problem.setTitle("Invalid document");
		return problem;
	}

	@ExceptionHandler(IngestionUnavailableException.class)
	ProblemDetail unavailable(IngestionUnavailableException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
		problem.setTitle("Service unavailable");
		return problem;
	}

}
