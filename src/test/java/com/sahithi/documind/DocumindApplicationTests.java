package com.sahithi.documind;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// The AI infrastructure is mocked so the context loads without Postgres or Ollama running.
@SpringBootTest
class DocumindApplicationTests {

	@MockitoBean
	VectorStore vectorStore;

	@MockitoBean
	ChatModel chatModel;

	@MockitoBean
	EmbeddingModel embeddingModel;

	@Test
	void contextLoads() {
	}

}
