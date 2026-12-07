package com.sahithi.documind.document;

/** A backing service (embedding model or vector database) failed while storing chunks. */
public class IngestionUnavailableException extends RuntimeException {

	public IngestionUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

}
