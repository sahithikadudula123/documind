package com.sahithi.documind.document;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;

import com.sahithi.documind.config.RagProperties;

/** Reads a PDF, splits it into chunks and stores them in the {@link VectorStore}. */
@Service
public class DocumentIngestionService {

	public static final String FILE_NAME = "fileName";

	public static final String PAGE = "page";

	private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

	private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

	private final VectorStore vectorStore;

	private final TokenTextSplitter splitter;

	public DocumentIngestionService(VectorStore vectorStore, RagProperties properties) {
		this.vectorStore = vectorStore;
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
		for (Document page : pages) {
			page.getMetadata().put(FILE_NAME, fileName);
			page.getMetadata().put(PAGE, page.getMetadata().get(PagePdfDocumentReader.METADATA_START_PAGE_NUMBER));
		}

		List<Document> chunks = this.splitter.apply(pages);
		if (chunks.isEmpty()) {
			throw new InvalidDocumentException("The PDF contains no extractable text (is it a scanned image?).");
		}

		try {
			this.vectorStore.add(chunks);
		}
		catch (RuntimeException ex) {
			log.error("Failed to store {} chunks for '{}'", chunks.size(), fileName, ex);
			throw new IngestionUnavailableException("Could not store the document: the embedding model or database is unavailable.", ex);
		}

		log.info("Ingested '{}': {} pages, {} chunks", fileName, pages.size(), chunks.size());
		return new IngestResult(fileName, pages.size(), chunks.size());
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
