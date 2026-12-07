package com.sahithi.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tunable RAG settings, bound from {@code documind.rag.*} in application.yaml.
 *
 * @param chunkSize           target tokens per chunk when splitting documents
 * @param topK                maximum number of chunks retrieved per question
 * @param similarityThreshold minimum cosine similarity (0..1) for a chunk to count as relevant
 */
@ConfigurationProperties(prefix = "documind.rag")
public record RagProperties(int chunkSize, int topK, double similarityThreshold) {

	public RagProperties {
		if (chunkSize <= 0) {
			chunkSize = 500;
		}
		if (topK <= 0) {
			topK = 4;
		}
	}
}
