package com.sahithi.documind.document;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

	private final DocumentIngestionService ingestionService;

	private final DocumentCatalog catalog;

	public DocumentController(DocumentIngestionService ingestionService, DocumentCatalog catalog) {
		this.ingestionService = ingestionService;
		this.catalog = catalog;
	}

	@GetMapping
	public List<StoredDocument> list() {
		return this.catalog.list();
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public IngestResult upload(@RequestPart("file") MultipartFile file) throws IOException {
		// Strip any client-supplied directory part; keep only the bare file name.
		// Normalise Windows separators first: getFilename only splits on '/'.
		String original = file.getOriginalFilename() == null ? null : file.getOriginalFilename().replace('\\', '/');
		String name = StringUtils.getFilename(original);
		return this.ingestionService.ingest(StringUtils.hasText(name) ? name : "unnamed.pdf", file.getBytes());
	}

}
