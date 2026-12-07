package com.sahithi.documind.chat;

/**
 * A chunk the answer was grounded in.
 *
 * @param fileName document the chunk came from
 * @param page     1-based page number, or null if unknown
 * @param snippet  start of the chunk text
 */
public record Source(String fileName, Integer page, String snippet) {
}
