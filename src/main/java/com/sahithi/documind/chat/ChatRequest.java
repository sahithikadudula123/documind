package com.sahithi.documind.chat;

import jakarta.validation.constraints.NotBlank;

/** @param question the user's question, must not be blank */
public record ChatRequest(@NotBlank(message = "must not be blank") String question) {
}
