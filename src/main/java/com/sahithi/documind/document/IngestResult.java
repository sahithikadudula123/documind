package com.sahithi.documind.document;

/**
 * Outcome of ingesting one document.
 *
 * @param fileName name of the uploaded file
 * @param pages    number of PDF pages read
 * @param chunks   number of chunks stored in the vector store
 */
public record IngestResult(String fileName, int pages, int chunks) {
}
