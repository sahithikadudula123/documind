package com.sahithi.documind.document;

import java.util.List;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes chunks to the {@link VectorStore}. Separate from {@link DocumentIngestionService} so that
 * failing to open or commit the transaction surfaces inside that service's error handling.
 */
@Component
class ChunkStore {

	private final VectorStore vectorStore;

	ChunkStore(VectorStore vectorStore) {
		this.vectorStore = vectorStore;
	}

	/** Swaps the stored chunks of a file for new ones. If adding fails, the delete is rolled back. */
	@Transactional
	public void replace(String fileName, List<Document> chunks) {
		this.vectorStore.delete(new FilterExpressionBuilder().eq(DocumentIngestionService.FILE_NAME, fileName).build());
		this.vectorStore.add(chunks);
	}

}
