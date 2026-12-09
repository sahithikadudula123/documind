package com.sahithi.documind.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import com.sahithi.documind.config.RagProperties;

/**
 * Checks rollback against a real transaction manager and database. PgVectorStore's SQL is
 * Postgres-only, so a stand-in store runs equivalent statements on in-memory H2.
 */
@SpringJUnitConfig
class ChunkReplaceTransactionTests {

	@Configuration(proxyBeanMethods = false)
	@EnableTransactionManagement
	@Import({ ChunkStore.class, DocumentIngestionService.class })
	static class Config {

		@Bean
		DataSource dataSource() {
			return new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2).generateUniqueName(true).build();
		}

		@Bean
		JdbcTemplate jdbcTemplate(DataSource dataSource) {
			return new JdbcTemplate(dataSource);
		}

		@Bean
		PlatformTransactionManager transactionManager(DataSource dataSource) {
			return new DataSourceTransactionManager(dataSource);
		}

		@Bean
		VectorStore vectorStore() {
			return mock(VectorStore.class);
		}

		@Bean
		RagProperties ragProperties() {
			return new RagProperties(500, 4, 0.5);
		}

	}

	@Autowired
	DocumentIngestionService service;

	@Autowired
	VectorStore vectorStore;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		this.jdbcTemplate.execute("DROP TABLE IF EXISTS chunks");
		this.jdbcTemplate.execute("CREATE TABLE chunks (content VARCHAR(100))");
		this.jdbcTemplate.update("INSERT INTO chunks VALUES ('old')");
		doAnswer(invocation -> this.jdbcTemplate.update("DELETE FROM chunks")).when(this.vectorStore)
			.delete(any(Filter.Expression.class));
	}

	@Test
	void oldChunksSurviveWhenAddFails() {
		doAnswer(invocation -> {
			// Fail part-way through, after the delete and one insert have run.
			this.jdbcTemplate.update("INSERT INTO chunks VALUES ('new')");
			throw new IllegalStateException("embedding model down");
		}).when(this.vectorStore).add(anyList());

		assertThatThrownBy(() -> this.service.ingest("a.pdf", PdfFixtures.pdf("hello world, this is some text.")))
			.isInstanceOf(IngestionUnavailableException.class);

		assertThat(stored()).containsExactly("old");
	}

	@Test
	void oldChunksAreReplacedWhenAddSucceeds() {
		doAnswer(invocation -> this.jdbcTemplate.update("INSERT INTO chunks VALUES ('new')")).when(this.vectorStore)
			.add(anyList());

		this.service.ingest("a.pdf", PdfFixtures.pdf("hello world, this is some text."));

		assertThat(stored()).containsExactly("new");
	}

	private java.util.List<String> stored() {
		return this.jdbcTemplate.queryForList("SELECT content FROM chunks", String.class);
	}

}
