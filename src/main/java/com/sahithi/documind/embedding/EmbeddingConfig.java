package com.sahithi.documind.embedding;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration(proxyBeanMethods = false)
class EmbeddingConfig {

	/** Primary, so the vector store gets this instead of the auto-configured Ollama model it wraps. */
	@Bean
	@Primary
	EmbeddingModel prefixingEmbeddingModel(OllamaEmbeddingModel ollamaEmbeddingModel) {
		return new NomicPrefixEmbeddingModel(ollamaEmbeddingModel);
	}

}
