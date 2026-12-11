package com.sahithi.documind.document;

/**
 * One stored document, as listed by {@code GET /api/documents}.
 *
 * @param fileName name the PDF was uploaded under
 * @param chunks   number of chunks stored for it
 */
public record StoredDocument(String fileName, int chunks) {
}
