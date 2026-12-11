package com.sahithi.documind.document;

import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Lists what is stored. The {@code VectorStore} API only searches, so this reads the
 * {@code vector_store} table that Spring AI's pgvector store creates, grouping chunks by the
 * file name kept in their metadata.
 */
@Component
class DocumentCatalog {

	private static final String SQL = """
			SELECT metadata ->> '%s' AS file_name, count(*) AS chunks
			FROM vector_store
			WHERE metadata ->> '%s' IS NOT NULL
			GROUP BY file_name
			ORDER BY file_name
			""".formatted(DocumentIngestionService.FILE_NAME, DocumentIngestionService.FILE_NAME);

	private final JdbcTemplate jdbcTemplate;

	DocumentCatalog(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	List<StoredDocument> list() {
		try {
			return this.jdbcTemplate.query(SQL,
					(rs, rowNum) -> new StoredDocument(rs.getString("file_name"), rs.getInt("chunks")));
		}
		catch (DataAccessException ex) {
			throw new IngestionUnavailableException("Could not read the stored documents.", ex);
		}
	}

}
