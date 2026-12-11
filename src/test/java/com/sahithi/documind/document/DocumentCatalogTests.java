package com.sahithi.documind.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

/**
 * The query itself uses Postgres JSON operators, so it can't run on H2; it is checked by hand against
 * the real database. These tests cover the row mapping and the error handling.
 */
class DocumentCatalogTests {

	private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

	private final DocumentCatalog catalog = new DocumentCatalog(this.jdbc);

	@Test
	@SuppressWarnings("unchecked")
	void mapsRowsToFileNameAndChunkCount() throws Exception {
		ArgumentCaptor<RowMapper<StoredDocument>> mapper = ArgumentCaptor.forClass(RowMapper.class);
		when(this.jdbc.query(anyString(), mapper.capture())).thenReturn(List.of());
		this.catalog.list();

		ResultSet rs = mock(ResultSet.class);
		when(rs.getString("file_name")).thenReturn("a.pdf");
		when(rs.getInt("chunks")).thenReturn(7);

		assertThat(mapper.getValue().mapRow(rs, 0)).isEqualTo(new StoredDocument("a.pdf", 7));
	}

	@Test
	@SuppressWarnings("unchecked")
	void queryGroupsByTheFileNameMetadata() {
		when(this.jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of());
		this.catalog.list();

		ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
		verify(this.jdbc).query(sql.capture(), any(RowMapper.class));
		assertThat(sql.getValue()).contains("metadata ->> 'fileName'").contains("GROUP BY").contains("vector_store");
	}

	@Test
	@SuppressWarnings("unchecked")
	void databaseFailureBecomesUnavailable() {
		when(this.jdbc.query(anyString(), any(RowMapper.class)))
			.thenThrow(new DataAccessResourceFailureException("connection refused"));

		assertThatThrownBy(this.catalog::list).isInstanceOf(IngestionUnavailableException.class);
	}

}
