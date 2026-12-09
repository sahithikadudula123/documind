package com.sahithi.documind.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Drives a real {@link PgVectorStore} (database mocked) to check what actually reaches the embedding model. */
class NomicPrefixEmbeddingModelTests {

	private final List<String> embedded = new ArrayList<>();

	private JdbcTemplate jdbcTemplate;

	private PgVectorStore store;

	/** Stands in for Ollama: records every text it is asked to embed. */
	private final EmbeddingModel recorder = new EmbeddingModel() {

		@Override
		public EmbeddingResponse call(EmbeddingRequest request) {
			NomicPrefixEmbeddingModelTests.this.embedded.addAll(request.getInstructions());
			List<Embedding> results = new ArrayList<>();
			for (int i = 0; i < request.getInstructions().size(); i++) {
				results.add(new Embedding(new float[] { 1f }, i));
			}
			return new EmbeddingResponse(results);
		}

		@Override
		public float[] embed(Document document) {
			return embed(document.getText());
		}

	};

	private final NomicPrefixEmbeddingModel model = new NomicPrefixEmbeddingModel(this.recorder);

	@BeforeEach
	void setUp() {
		this.jdbcTemplate = mock(JdbcTemplate.class, RETURNS_DEFAULTS);
		this.store = PgVectorStore.builder(this.jdbcTemplate, this.model).dimensions(1).build();
	}

	@Test
	void documentsAreEmbeddedWithPrefixButStoredClean() throws Exception {
		Document document = new Document("The sky is blue.", Map.of("fileName", "a.pdf"));

		this.store.add(List.of(document));

		assertThat(this.embedded).containsExactly("search_document: The sky is blue.");
		assertThat(document.getText()).isEqualTo("The sky is blue.");

		ArgumentCaptor<BatchPreparedStatementSetter> setter = ArgumentCaptor.forClass(BatchPreparedStatementSetter.class);
		verify(this.jdbcTemplate).batchUpdate(anyString(), setter.capture());
		PreparedStatement statement = mock(PreparedStatement.class);
		setter.getValue().setValues(statement, 0);
		// Parameter 2 is the content column.
		verify(statement).setString(2, "The sky is blue.");
	}

	@Test
	void queriesAreEmbeddedWithQueryPrefix() {
		this.store.similaritySearch(SearchRequest.builder().query("what colour is the sky?").build());

		assertThat(this.embedded).containsExactly("search_query: what colour is the sky?");
		verify(this.jdbcTemplate).query(anyString(), any(RowMapper.class), any(Object[].class));
	}

	@Test
	void singleDocumentEmbeddingGetsDocumentPrefixOnly() {
		this.model.embed(new Document("text"));

		assertThat(this.embedded).containsExactly("search_document: text");
	}

}
