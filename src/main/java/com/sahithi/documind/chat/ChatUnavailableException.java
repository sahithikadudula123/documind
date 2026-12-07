package com.sahithi.documind.chat;

/** The embedding model, vector database or chat model failed while answering. */
public class ChatUnavailableException extends RuntimeException {

	public ChatUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

}
