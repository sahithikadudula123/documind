package com.sahithi.documind.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import com.sahithi.documind.config.RagProperties;

class DocumentIngestionServiceTests {

	private VectorStore vectorStore;

	private DocumentIngestionService service;

	@BeforeEach
	void setUp() {
		this.vectorStore = mock(VectorStore.class);
		// Small chunk size so a short fixture still produces several chunks.
		this.service = new DocumentIngestionService(this.vectorStore, new RagProperties(20, 4, 0.5));
	}

	@Test
	@SuppressWarnings("unchecked")
	void storesChunksWithFileNameAndPageMetadata() {
		String page1 = "alpha ".repeat(60).trim() + ".";
		String page2 = "bravo ".repeat(60).trim() + ".";

		IngestResult result = this.service.ingest("notes.pdf", PdfFixtures.pdf(page1, page2));

		ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
		verify(this.vectorStore).add(captor.capture());
		List<Document> stored = captor.getValue();

		assertThat(result.fileName()).isEqualTo("notes.pdf");
		assertThat(result.pages()).isEqualTo(2);
		assertThat(result.chunks()).isEqualTo(stored.size()).isGreaterThan(2);
		assertThat(stored).allSatisfy(chunk -> assertThat(chunk.getMetadata()).containsEntry("fileName", "notes.pdf"));
		assertThat(stored).filteredOn(c -> c.getText().contains("alpha"))
			.isNotEmpty()
			.allSatisfy(c -> assertThat(c.getMetadata()).containsEntry("page", 1));
		assertThat(stored).filteredOn(c -> c.getText().contains("bravo"))
			.isNotEmpty()
			.allSatisfy(c -> assertThat(c.getMetadata()).containsEntry("page", 2));
	}

	@Test
	void rejectsEmptyFile() {
		assertThatThrownBy(() -> this.service.ingest("a.pdf", new byte[0]))
			.isInstanceOf(InvalidDocumentException.class)
			.hasMessageContaining("empty");
		verifyNoInteractions(this.vectorStore);
	}

	@Test
	void rejectsNonPdfContent() {
		byte[] text = "just some text".getBytes(StandardCharsets.UTF_8);
		assertThatThrownBy(() -> this.service.ingest("a.pdf", text))
			.isInstanceOf(InvalidDocumentException.class)
			.hasMessageContaining("not a PDF");
		verifyNoInteractions(this.vectorStore);
	}

	@Test
	void rejectsCorruptPdf() {
		byte[] corrupt = "%PDF-1.7 this is not really a pdf".getBytes(StandardCharsets.UTF_8);
		assertThatThrownBy(() -> this.service.ingest("a.pdf", corrupt))
			.isInstanceOf(InvalidDocumentException.class)
			.hasMessageContaining("could not be read");
		verifyNoInteractions(this.vectorStore);
	}

	@Test
	void rejectsPdfWithoutExtractableText() {
		assertThatThrownBy(() -> this.service.ingest("blank.pdf", PdfFixtures.pdf((String) null)))
			.isInstanceOf(InvalidDocumentException.class)
			.hasMessageContaining("no extractable text");
		verify(this.vectorStore, never()).add(anyList());
	}

	@Test
	void translatesVectorStoreFailureToUnavailable() {
		doThrow(new IllegalStateException("connection refused")).when(this.vectorStore).add(anyList());

		assertThatThrownBy(() -> this.service.ingest("a.pdf", PdfFixtures.pdf("hello world, this is some text.")))
			.isInstanceOf(IngestionUnavailableException.class)
			.hasCauseInstanceOf(IllegalStateException.class);
	}

}
