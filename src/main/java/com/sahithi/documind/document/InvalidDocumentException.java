package com.sahithi.documind.document;

/** The uploaded file is empty, not a PDF, unreadable, or contains no extractable text. */
public class InvalidDocumentException extends RuntimeException {

	public InvalidDocumentException(String message) {
		super(message);
	}

	public InvalidDocumentException(String message, Throwable cause) {
		super(message, cause);
	}

}
