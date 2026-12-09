package com.sahithi.documind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

// The AI infrastructure is mocked so the context loads without Postgres or Ollama running.
@SpringBootTest
class DocumindApplicationTests {

	@MockitoBean
	VectorStore vectorStore;

	@MockitoBean
	ChatModel chatModel;

	@Autowired
	EmbeddingModel embeddingModel;

	@Autowired
	RetryTemplate retryTemplate;

	@Test
	void contextLoads() {
	}

	@Test
	void unreachableModelIsTriedTwiceThenGivenUp() {
		AtomicInteger calls = new AtomicInteger();

		assertThatThrownBy(() -> this.retryTemplate.execute(() -> {
			calls.incrementAndGet();
			throw new ResourceAccessException("Connection refused");
		})).isInstanceOf(RetryException.class);

		assertThat(calls).hasValue(2);
	}

	@Test
	void primaryEmbeddingModelAddsNomicPrefixes() {
		assertThat(this.embeddingModel.getClass().getSimpleName()).isEqualTo("NomicPrefixEmbeddingModel");
	}

}
