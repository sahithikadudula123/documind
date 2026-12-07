package com.sahithi.documind.chat;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps chat failures to RFC 9457 problem responses. Validation errors are already handled by the
 * {@code ResponseEntityExceptionHandler} in the document package (it is application-wide), so only
 * the chat-specific exception lives here.
 */
@RestControllerAdvice
public class ChatExceptionHandler {

	@ExceptionHandler(ChatUnavailableException.class)
	ProblemDetail unavailable(ChatUnavailableException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
		problem.setTitle("Service unavailable");
		return problem;
	}

}
