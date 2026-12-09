package com.sahithi.documind.embedding;

import java.util.List;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Adds the task prefixes nomic-embed-text was trained with. Only the text sent to the model changes;
 * the {@link Document}s, and so the stored content, are left untouched.
 * <p>
 * Relies on how {@code PgVectorStore} (Spring AI 2.0.3) calls the model: documents go through
 * {@code embed(List<Document>, ..)}, whose default implementation reads {@link #getEmbeddingContent},
 * and queries go through {@link #embed(String)}. {@link #call} and {@code embed(List<String>)} add no prefix.
 */
class NomicPrefixEmbeddingModel implements EmbeddingModel {

	static final String DOCUMENT_PREFIX = "search_document: ";

	static final String QUERY_PREFIX = "search_query: ";

	private final EmbeddingModel delegate;

	NomicPrefixEmbeddingModel(EmbeddingModel delegate) {
		this.delegate = delegate;
	}

	@Override
	public String getEmbeddingContent(Document document) {
		return DOCUMENT_PREFIX + this.delegate.getEmbeddingContent(document);
	}

	@Override
	public float[] embed(Document document) {
		return this.delegate.embed(getEmbeddingContent(document));
	}

	/** A bare string is treated as a search query. */
	@Override
	public float[] embed(String text) {
		return this.delegate.embed(QUERY_PREFIX + text);
	}

	@Override
	public EmbeddingResponse call(EmbeddingRequest request) {
		return this.delegate.call(request);
	}

	@Override
	public int dimensions() {
		return this.delegate.dimensions();
	}

}
