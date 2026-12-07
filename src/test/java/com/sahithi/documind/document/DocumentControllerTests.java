package com.sahithi.documind.document;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DocumentController.class)
class DocumentControllerTests {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	DocumentIngestionService service;

	private static MockMultipartFile file(String name, byte[] content) {
		return new MockMultipartFile("file", name, MediaType.APPLICATION_PDF_VALUE, content);
	}

	@Test
	void returns201WithSummary() throws Exception {
		given(this.service.ingest(eq("report.pdf"), any())).willReturn(new IngestResult("report.pdf", 3, 12));

		this.mvc.perform(multipart("/api/documents").file(file("report.pdf", new byte[] { 1 })))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.fileName").value("report.pdf"))
			.andExpect(jsonPath("$.pages").value(3))
			.andExpect(jsonPath("$.chunks").value(12));
	}

	@Test
	void stripsDirectoryFromClientFileName() throws Exception {
		given(this.service.ingest(eq("report.pdf"), any())).willReturn(new IngestResult("report.pdf", 1, 1));

		this.mvc.perform(multipart("/api/documents").file(file("..\\..\\secret\\report.pdf", new byte[] { 1 })))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.fileName").value("report.pdf"));
	}

	@Test
	void returns400ProblemDetailForInvalidDocument() throws Exception {
		given(this.service.ingest(any(), any())).willThrow(new InvalidDocumentException("The uploaded file is not a PDF."));

		this.mvc.perform(multipart("/api/documents").file(file("x.pdf", new byte[] { 1 })))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.title").value("Invalid document"))
			.andExpect(jsonPath("$.detail").value("The uploaded file is not a PDF."));
	}

	@Test
	void returns503ProblemDetailWhenBackendDown() throws Exception {
		given(this.service.ingest(any(), any()))
			.willThrow(new IngestionUnavailableException("Could not store the document.", new RuntimeException("down")));

		this.mvc.perform(multipart("/api/documents").file(file("x.pdf", new byte[] { 1 })))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.status").value(503))
			.andExpect(jsonPath("$.title").value("Service unavailable"));
	}

	@Test
	void returns400WhenFilePartMissing() throws Exception {
		this.mvc.perform(multipart("/api/documents").file(new MockMultipartFile("other", new byte[] { 1 })))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400));
	}

}
