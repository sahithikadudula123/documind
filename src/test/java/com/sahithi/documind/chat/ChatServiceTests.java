package com.sahithi.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.sahithi.documind.config.RagProperties;

class ChatServiceTests {

	private VectorStore vectorStore;

	private ChatClient chatClient;

	private ChatService service;

	@BeforeEach
	void setUp() {
		this.vectorStore = mock(VectorStore.class);
		this.chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
		this.service = new ChatService(this.vectorStore, this.chatClient, new RagProperties(500, 3, 0.6));
	}

	private static Document chunk(String text, String fileName, int page) {
		return chunk(text, fileName, page, 0.9);
	}

	private static Document chunk(String text, String fileName, int page, double score) {
		return Document.builder().text(text).metadata(Map.of("fileName", fileName, "page", page)).score(score).build();
	}

	private void llmReplies(String reply) {
		when(this.chatClient.prompt().system(anyString()).user(anyString()).call().content()).thenReturn(reply);
	}

	@Test
	void noHitsReturnsIDontKnowWithoutCallingLlm() {
		when(this.vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

		ChatResponse response = this.service.answer("anything?");

		assertThat(response.answer()).isEqualTo("I don't know");
		assertThat(response.sources()).isEmpty();
		verifyNoInteractions(this.chatClient);
	}

	@Test
	void searchUsesTopKAndNoThreshold() {
		when(this.vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

		this.service.answer("what is X?");

		ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
		verify(this.vectorStore).similaritySearch(captor.capture());
		assertThat(captor.getValue().getQuery()).isEqualTo("what is X?");
		assertThat(captor.getValue().getTopK()).isEqualTo(3);
		assertThat(captor.getValue().getSimilarityThreshold()).isEqualTo(SearchRequest.SIMILARITY_THRESHOLD_ACCEPT_ALL);
	}

	@Test
	void onlyHitsReachingTheThresholdAreUsed() {
		when(this.vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List
			.of(chunk("Above.", "a.pdf", 1, 0.8), chunk("Exactly.", "a.pdf", 2, 0.6), chunk("Below.", "a.pdf", 3, 0.59)));
		llmReplies("Answer.");

		ChatResponse response = this.service.answer("q");

		assertThat(response.sources()).extracting(Source::snippet).containsExactly("Above.", "Exactly.");
		ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
		verify(this.chatClient.prompt().system(anyString()), atLeastOnce()).user(user.capture());
		assertThat(user.getValue()).doesNotContain("Below.");
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void rejectedHitsAreStillLoggedAndLlmIsSkipped(CapturedOutput output) {
		when(this.vectorStore.similaritySearch(any(SearchRequest.class)))
			.thenReturn(List.of(chunk("Off topic.", "a.pdf", 1, 0.25)));

		ChatResponse response = this.service.answer("q");

		assertThat(response.answer()).isEqualTo("I don't know");
		assertThat(output).contains("score=0.25 passed=false");
		verifyNoInteractions(this.chatClient);
	}

	@Test
	void hitsAreSentToLlmAndReturnedAsSources() {
		String longText = "Alpha ".repeat(100);
		when(this.vectorStore.similaritySearch(any(SearchRequest.class)))
			.thenReturn(List.of(chunk("The sky is blue.", "a.pdf", 2), chunk(longText, "b.pdf", 5)));
		llmReplies("The sky is blue.");

		ChatResponse response = this.service.answer("What colour is the sky?");

		assertThat(response.answer()).isEqualTo("The sky is blue.");
		assertThat(response.sources()).hasSize(2);
		assertThat(response.sources().get(0)).isEqualTo(new Source("a.pdf", 2, "The sky is blue."));
		assertThat(response.sources().get(1).fileName()).isEqualTo("b.pdf");
		assertThat(response.sources().get(1).page()).isEqualTo(5);
		assertThat(response.sources().get(1).snippet()).hasSizeLessThan(longText.length()).endsWith("...");

		ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
		verify(this.chatClient.prompt(), atLeastOnce()).system(system.capture());
		verify(this.chatClient.prompt().system(anyString()), atLeastOnce()).user(user.capture());
		assertThat(system.getValue()).contains("ONLY").contains("I don't know");
		assertThat(user.getValue()).contains("The sky is blue.", "Alpha Alpha", "What colour is the sky?");
	}

	@Test
	void llmSayingIDontKnowDropsSources() {
		when(this.vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk("Unrelated.", "a.pdf", 1)));
		llmReplies("I don't know.");

		ChatResponse response = this.service.answer("Who won?");

		assertThat(response.answer()).isEqualTo("I don't know");
		assertThat(response.sources()).isEmpty();
	}

	@Test
	void vectorStoreFailureBecomesUnavailable() {
		when(this.vectorStore.similaritySearch(any(SearchRequest.class))).thenThrow(new IllegalStateException("db down"));

		assertThatThrownBy(() -> this.service.answer("q"))
			.isInstanceOf(ChatUnavailableException.class)
			.hasCauseInstanceOf(IllegalStateException.class);
		verifyNoInteractions(this.chatClient);
	}

	@Test
	void llmFailureBecomesUnavailable() {
		when(this.vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk("t", "a.pdf", 1)));
		when(this.chatClient.prompt().system(anyString()).user(anyString()).call().content())
			.thenThrow(new IllegalStateException("connection refused"));

		assertThatThrownBy(() -> this.service.answer("q"))
			.isInstanceOf(ChatUnavailableException.class)
			.hasCauseInstanceOf(IllegalStateException.class);
	}

}
