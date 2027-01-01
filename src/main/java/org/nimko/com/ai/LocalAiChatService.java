package org.nimko.com.ai;

import java.time.Duration;
import java.util.List;
import org.nimko.com.config.AiChatProperties;
import org.nimko.com.util.BotUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Calls the local OpenAI-compatible endpoint (Ollama on the same device) for the "lama" prefix.
 * No API key, no model fallback: one configured model, generous read timeout because a phone CPU
 * can be slow.
 */
public class LocalAiChatService {

  private static final Logger log = LoggerFactory.getLogger(LocalAiChatService.class);
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(120);
  private static final double TEMPERATURE = 0.3d;

  private final RestClient restClient;
  private final String model;

  public LocalAiChatService(final AiChatProperties aiProperties) {
    final AiChatProperties.Local local = aiProperties.local();
    this.model = local != null && StringUtils.isNotBlank(local.model()) ? local.model() : "bot-qwen";
    final String baseUrl = local != null && StringUtils.isNotBlank(local.baseUrl())
        ? local.baseUrl()
        : "http://localhost:11434";
    this.restClient = buildClient(baseUrl);
    log.info("LocalAiChatService configured with model {} at {}", model, baseUrl);
  }

  /**
   * Sends a system prompt plus the user message and returns the answer text.
   */
  public String ask(final String systemPrompt, final String userMessage) {
    final List<LocalAiChatService.ChatMessage> messages = List.of(
        new LocalAiChatService.ChatMessage("system", systemPrompt),
        new LocalAiChatService.ChatMessage("user", userMessage));
    final LocalAiChatService.ChatCompletionResponse response = post(messages);
    return extractContent(response.choices().get(0).message());
  }

  private static String extractContent(final ChatMessage message) {
    if (message == null || message.content() == null) {
      return null;
    }
    return message.content().toString();
  }

  private RestClient buildClient(final String baseUrl) {
    return RestClient.builder()
        .baseUrl(baseUrl + "/v1")
        .requestFactory(requestFactory())
        .build();
  }

  private ClientHttpRequestFactory requestFactory() {
    final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(CONNECT_TIMEOUT);
    factory.setReadTimeout(READ_TIMEOUT);
    return factory;
  }

  private LocalAiChatService.ChatCompletionResponse post(
      final List<LocalAiChatService.ChatMessage> messages) {
    final LocalAiChatService.ChatCompletionRequest request =
        new LocalAiChatService.ChatCompletionRequest(model, messages, TEMPERATURE, null);
    return restClient.post()
        .uri("/chat/completions")
        .contentType(MediaType.APPLICATION_JSON)
        .body(request)
        .retrieve()
        .body(LocalAiChatService.ChatCompletionResponse.class);
  }

  record ChatMessage(String role, String content) {
  }

  record ChatCompletionRequest(
      String model,
      List<ChatMessage> messages,
      Double temperature,
      Integer max_tokens) {
  }

  record Choice(ChatMessage message) {
  }

  record ChatCompletionResponse(List<Choice> choices) {
  }
}