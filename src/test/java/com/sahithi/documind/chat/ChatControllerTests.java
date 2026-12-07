package com.sahithi.documind.chat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ChatController.class)
class ChatControllerTests {

	@Autowired
	MockMvc mvc;

	@MockitoBean
	ChatService service;

	private org.springframework.test.web.servlet.ResultActions chat(String json) throws Exception {
		return this.mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content(json));
	}

	@Test
	void returnsAnswerAndSources() throws Exception {
		given(this.service.answer("What is X?"))
			.willReturn(new ChatResponse("X is Y.", List.of(new Source("a.pdf", 2, "X is Y because..."))));

		chat("{\"question\":\"What is X?\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.answer").value("X is Y."))
			.andExpect(jsonPath("$.sources[0].fileName").value("a.pdf"))
			.andExpect(jsonPath("$.sources[0].page").value(2))
			.andExpect(jsonPath("$.sources[0].snippet").value("X is Y because..."));
	}

	@Test
	void rejectsBlankQuestionWith400() throws Exception {
		chat("{\"question\":\"   \"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
		verifyNoInteractions(this.service);
	}

	@Test
	void rejectsMissingQuestionWith400() throws Exception {
		chat("{}").andExpect(status().isBadRequest());
		verifyNoInteractions(this.service);
	}

	@Test
	void rejectsMalformedBodyWith400() throws Exception {
		chat("not json").andExpect(status().isBadRequest());
	}

	@Test
	void returns503ProblemDetailWhenOllamaFails() throws Exception {
		given(this.service.answer(any())).willThrow(new ChatUnavailableException("The chat model is unavailable.", new RuntimeException("down")));

		chat("{\"question\":\"hi\"}")
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.status").value(503))
			.andExpect(jsonPath("$.title").value("Service unavailable"))
			.andExpect(jsonPath("$.detail").value("The chat model is unavailable."));
	}

}
