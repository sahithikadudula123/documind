package com.sahithi.documind.document;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;

import com.sahithi.documind.config.RagProperties;

/** Reads a PDF, splits it into chunks and stores them through {@link ChunkStore}, replacing any earlier upload of the same file name. */
@Service
public class DocumentIngestionService {

	public static final String FILE_NAME = "fileName";

	public static final String PAGE = "page";

	/** Position of the chunk within its page, from 0. */
	public static final String CHUNK_INDEX = "chunk_index";

	/** (?U) also matches Unicode whitespace, such as the non-breaking spaces common in PDFs. */
	private static final Pattern WHITESPACE = Pattern.compile("(?U)\\s+");

	private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

	private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

	private final ChunkStore chunkStore;

	private final TokenTextSplitter splitter;

	public DocumentIngestionService(ChunkStore chunkStore, RagProperties properties) {
		this.chunkStore = chunkStore;
		this.splitter = TokenTextSplitter.builder().withChunkSize(properties.chunkSize()).build();
	}

	public IngestResult ingest(String fileName, byte[] content) {
		if (content == null || content.length == 0) {
			throw new InvalidDocumentException("The uploaded file is empty.");
		}
		if (!isPdf(content)) {
			throw new InvalidDocumentException("The uploaded file is not a PDF.");
		}

		List<Document> pages = readPages(fileName, content);
		List<Document> chunks = this.splitter.apply(pages).stream().map(chunk -> clean(fileName, chunk)).toList();
		if (chunks.isEmpty()) {
			throw new InvalidDocumentException("The PDF contains no extractable text (is it a scanned image?).");
		}

		try {
			this.chunkStore.replace(fileName, chunks);
		}
		catch (RuntimeException ex) {
			log.error("Failed to store {} chunks for '{}'", chunks.size(), fileName, ex);
			throw new IngestionUnavailableException("Could not store the document: the embedding model or database is unavailable.", ex);
		}

		log.info("Ingested '{}': {} pages, {} chunks", fileName, pages.size(), chunks.size());
		return new IngestResult(fileName, pages.size(), chunks.size());
	}

	/** Normalises the text and replaces the reader's and splitter's metadata with only our own keys. */
	private static Document clean(String fileName, Document chunk) {
		String text = WHITESPACE.matcher(chunk.getText()).replaceAll(" ").strip();
		Map<String, Object> metadata = Map.of(FILE_NAME, fileName,
				PAGE, chunk.getMetadata().get(PagePdfDocumentReader.METADATA_START_PAGE_NUMBER),
				CHUNK_INDEX, chunk.getMetadata().get(CHUNK_INDEX));
		return new Document(text, metadata);
	}

	private List<Document> readPages(String fileName, byte[] content) {
		ByteArrayResource resource = new ByteArrayResource(content) {
			@Override
			public String getFilename() {
				return fileName;
			}
		};
		try {
			return new PagePdfDocumentReader(resource).get();
		}
		catch (RuntimeException ex) {
			throw new InvalidDocumentException("The PDF could not be read: it is corrupt or password-protected.", ex);
		}
	}

	private static boolean isPdf(byte[] content) {
		if (content.length < PDF_MAGIC.length) {
			return false;
		}
		for (int i = 0; i < PDF_MAGIC.length; i++) {
			if (content[i] != PDF_MAGIC[i]) {
				return false;
			}
		}
		return true;
	}

}
