package org.nimko.com.ai;

import static org.nimko.com.util.BotUtils.buildUserContentNew;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.nimko.com.config.AiChatProperties;
import org.nimko.com.util.BotUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.client.RestClient;

public class AiChatService {

  private static final Logger log = LoggerFactory.getLogger(AiChatService.class);
  private static final int MAX_TOKENS = 8000;
  private static final double SYSTEM_PROMPT_TEMPERATURE = 0.3d;
  private static final double TRANSLATION_TEMPERATURE = 0.2d;
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);
  private static final Duration READ_TIMEOUT = Duration.ofMinutes(5);
  /** Pause before the single repeat of an overloaded model: enough for a demand spike. */
  private static final long RETRY_DELAY_MILLIS = 700L;
  private static final String NOT_CONFIGURED = "AI provider is not configured.";
  private static final String REQUEST_FAILED = "AI provider request failed.";
  private static final String EMPTY_RESPONSE = "AI provider returned an empty response.";
  private final String transcriptionModel;

  private final AiChatProperties properties;
  private final RestClient primaryRestClient;
  private final RestClient secondaryRestClient;
  private final Clock clock;
  /** Chain position the requested model has dropped to today, by requested model. */
  private final Map<String, Integer> stageByModel = new HashMap<>();
  private LocalDate stageDay;

  public AiChatService(final String transcriptionModel, final AiChatProperties properties) {
    this(transcriptionModel, properties, Clock.systemDefaultZone());
  }

  public AiChatService(final String transcriptionModel, final AiChatProperties properties,
      final Clock clock) {
    this.clock = clock;
    this.transcriptionModel = transcriptionModel;
    this.properties = properties;
    this.primaryRestClient = buildClient(properties, properties.apiKey());
    // The second key is also a quota reserve, not only the news key: it is built whenever
    // it is filled in, so a rate limited request can be retried on it. A key equal to the
    // primary one would hit the very same quota, so it is ignored.
    this.secondaryRestClient = StringUtils.isNotBlank(properties.apiKeySecondary())
        && !properties.apiKeySecondary().equals(properties.apiKey())
        ? buildClient(properties, properties.apiKeySecondary())
        : null;
  }

  private RestClient buildClient(final AiChatProperties properties, final String key) {
    if (!properties.isConfigured() || StringUtils.isBlank(key)) {
      return null;
    }
    return RestClient.builder()
        .baseUrl(properties.apiBaseUrl())
        .defaultHeader("Authorization", "Bearer " + key)
        .requestFactory(requestFactory())
        .build();
  }

  /**
   * Clients to try, in order. The first one is the key this kind of request normally uses;
   * the other key follows as a reserve for when every model is rate limited on the first.
   */
  private List<RestClient> resolveClients(final boolean news) {
    final RestClient preferred =
        news && properties.enableSecondary() && secondaryRestClient != null
            ? secondaryRestClient
            : primaryRestClient;
    final RestClient reserve =
        preferred == primaryRestClient ? secondaryRestClient : primaryRestClient;

    final List<RestClient> clients = new ArrayList<>();
    if (preferred != null) {
      clients.add(preferred);
    }
    if (reserve != null && reserve != preferred) {
      clients.add(reserve);
    }
    return clients;
  }

  private ClientHttpRequestFactory requestFactory() {
    final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(CONNECT_TIMEOUT);
    factory.setReadTimeout(READ_TIMEOUT);
    return factory;
  }

  public String ask(final String prompt) {
    return askInternal(prompt, null, null, false, null);
  }

  public String askNews(final String prompt) {
    log.info("Ask news!!!");
    return askInternal(prompt, null, null, true, null);
  }

  public String askWithImage(final String prompt, final byte[] imageBytes, final String mimeType) {
    return askInternal(prompt, imageBytes, mimeType, false, null);
  }

  /**
   * A news post is processed as news whether or not it carries a picture. The picture is an
   * attachment to the text, so when the request that includes it fails - a model that will
   * not take images, a payload too large for the provider - the very same news prompt is
   * sent once more without it rather than leaving the post unanswered.
   */
  public String askNewsWithImage(final String prompt, final byte[] imageBytes,
      final String mimeType) {
    log.info("Ask news with image!!!");
    final String answer = askInternal(prompt, imageBytes, mimeType, true, null);

    final boolean hasImage = imageBytes != null && imageBytes.length > 0;
    if (!hasImage || !isProviderFailure(answer)) {
      return answer;
    }

    log.warn("News request with image came back as \"{}\", retrying the text alone", answer);
    return askInternal(prompt, null, null, true, null);
  }

  /** True when the answer is one of our own placeholders rather than a model reply. */
  private static boolean isProviderFailure(final String answer) {
    return REQUEST_FAILED.equals(answer) || EMPTY_RESPONSE.equals(answer);
  }

  public String askArticle(final String prompt) {
    log.info("Ask article!!!");
    return askInternalWithSystem(prompt, BotUtils.articlesPrompt());
  }

  public String askDoc(final String prompt) {
    log.info("Ask doc!!!");
    return askInternalWithSystem(prompt, BotUtils.docPrompt());
  }

  /**
   * Literary translation request. Uses a low temperature so the translation stays natural but
   * faithful to the original text, without the model inventing anything.
   */
  public String askTranslate(final String systemPrompt, final String prompt) {
    return askInternalWithSystem(prompt, systemPrompt, TRANSLATION_TEMPERATURE);
  }

  private String askInternalWithSystem(final String prompt, final String systemPrompt) {
    return askInternalWithSystem(prompt, systemPrompt, SYSTEM_PROMPT_TEMPERATURE);
  }

  private String askInternalWithSystem(final String prompt, final String systemPrompt,
      final double temperature) {
    if (!properties.isConfigured()) {
      return NOT_CONFIGURED;
    }

    final String userPrompt = StringUtils.isNotBlank(prompt) ? prompt.trim() : "";

    final List<RestClient> clients = resolveClients(false);
    if (clients.isEmpty()) {
      return NOT_CONFIGURED;
    }

    return postWithModelFallback(clients, properties.defaultModel(), List.of(
        new ChatMessage("system", systemPrompt),
        new ChatMessage("user", buildUserContentNew(userPrompt, null, null))
    ), temperature);
  }

  public String transcribeAudio(final byte[] audioBytes, final String mimeType) {
    final var result = askInternal(
        "Transcribe this audio. Return only the transcribed text, nothing else.",
        audioBytes, mimeType, false, transcriptionModel);
    log.info("Transcribed audio: {}", result);
    return result.trim();
  }

  public String transcribeVideo(final byte[] videoBytes, final String mimeType) {
    final var result = askInternal(
        "Transcribe this video. Return only the transcribed text, nothing else.",
        videoBytes, mimeType, false, transcriptionModel);
    log.info("Transcribed video: {}", result);
    return result.trim();
  }

  private String defaultSystemPrompt() {
    return StringUtils.isNotBlank(properties.systemPrompt())
        ? properties.systemPrompt()
        : "You are a concise assistant inside a bot.";
  }

  private String askInternal(final String prompt, final byte[] imageBytes, final String mimeType,
      final boolean news, final String model) {
    if (!properties.isConfigured()) {
      return NOT_CONFIGURED;
    }

    final double temperature = news ? 0.0d : 0.5d;
    final String userPrompt = StringUtils.isNotBlank(prompt)
        ? prompt.trim()
        : "Describe the image in detail.";

    final var currentModel = model != null ? model : properties.defaultModel();

    final List<RestClient> clients = resolveClients(news);
    if (clients.isEmpty()) {
      return NOT_CONFIGURED;
    }

    return postWithModelFallback(clients, currentModel, List.of(
        new ChatMessage("system", news ? BotUtils.newsPrompt() : defaultSystemPrompt()),
        new ChatMessage("user", buildUserContentNew(userPrompt, imageBytes, mimeType))
    ), temperature);
  }


  /**
   * Sends the request, walking down the Gemini model chain while the provider keeps
   * failing in a way worth repeating - an exhausted quota or a momentary overload - and
   * switching to the other API key once every model is exhausted on the current one. Any
   * other failure stops the walk at once: an older model or a second key would answer a
   * malformed request exactly the same way.
   *
   * <p>An overloaded model gets one immediate second attempt before the downgrade, because
   * a demand spike usually clears within a second and sliding down to lite for it is
   * wasteful. That repeat uses the reserve key when one is configured, falling back to the
   * same key after a short pause otherwise. An exhausted quota is not repeated on the same
   * key - it will not refill that fast.
   *
   * <p>The chain position a model has dropped to is remembered until the end of the day
   * (in the application time zone): later requests start there instead of retrying the
   * exhausted models. The first request of a new day starts at the top again. The key is
   * not remembered - every request begins on its preferred key.
   */
  private String postWithModelFallback(final List<RestClient> clients, final String model,
      final List<ChatMessage> messages, final double temperature) {
    final List<String> chain = GeminiModelFallback.chainFor(model);
    final int startStage = Math.min(currentStage(model), Math.max(0, chain.size() - 1));

    for (int keyIndex = 0; keyIndex < clients.size(); keyIndex++) {
      final RestClient client = clients.get(keyIndex);
      final boolean hasReserveKey = keyIndex < clients.size() - 1;
      boolean keyExhausted = false;

      for (int i = startStage; i < chain.size() && !keyExhausted; i++) {
        final String currentModel = chain.get(i);
        final boolean hasOlderModel = i < chain.size() - 1;

        RuntimeException failure;
        try {
          final String answer = post(client, currentModel, messages, temperature);
          rememberStage(model, i, startStage);
          return answer;
        } catch (final RuntimeException ex) {
          if (!GeminiModelFallback.isRetryable(ex)) {
            log.error("Failed to query AI provider with model {}", currentModel, ex);
            return REQUEST_FAILED;
          }
          failure = ex;
        }

        // A quota does not refill in a second, so only an overload is worth repeating.
        if (!GeminiModelFallback.isRateLimited(failure)) {
          // The repeat goes through the reserve key when there is one: a second key may be
          // routed elsewhere by the provider. Without it the same key is tried again after
          // a pause, which is all a demand spike usually needs.
          final RestClient retryClient = hasReserveKey ? clients.get(keyIndex + 1) : client;
          log.warn("Model {} is unavailable on API key #{}, retrying it once on key #{}",
              currentModel, keyIndex + 1, hasReserveKey ? keyIndex + 2 : keyIndex + 1);
          if (!hasReserveKey && !sleepBeforeRetry()) {
            return REQUEST_FAILED;
          }
          try {
            final String answer = post(retryClient, currentModel, messages, temperature);
            rememberStage(model, i, startStage);
            return answer;
          } catch (final RuntimeException ex) {
            if (!GeminiModelFallback.isRetryable(ex)) {
              log.error("Failed to query AI provider with model {}", currentModel, ex);
              return REQUEST_FAILED;
            }
            failure = ex;
          }
        }

        if (hasOlderModel) {
          log.warn("Model {} is unavailable on API key #{}, falling back to {}",
              currentModel, keyIndex + 1, chain.get(i + 1));
        } else if (hasReserveKey) {
          log.warn("Every model is unavailable on API key #{}, switching to key #{}",
              keyIndex + 1, keyIndex + 2);
          keyExhausted = true;
        } else {
          log.error("Every model is unavailable on every configured API key", failure);
          return REQUEST_FAILED;
        }
      }
    }

    return REQUEST_FAILED;
  }

  /** Chain position to start from today; resets to the top when a new day has begun. */
  private synchronized int currentStage(final String model) {
    final LocalDate today = LocalDate.now(clock);
    if (!today.equals(stageDay)) {
      if (!stageByModel.isEmpty()) {
        log.info("New day {}: AI model chain reset to the top", today);
      }
      stageByModel.clear();
      stageDay = today;
    }
    return stageByModel.getOrDefault(model, 0);
  }

  private synchronized void rememberStage(final String model, final int stage,
      final int startStage) {
    if (stage > startStage) {
      log.warn("Staying on chain position {} for model {} until the end of the day",
          stage, model);
      stageByModel.put(model, stage);
    }
  }

  private String post(final RestClient client, final String model,
      final List<ChatMessage> messages, final double temperature) {
    final String answer = readContent(client.post()
        .uri("/chat/completions")
        .contentType(MediaType.APPLICATION_JSON)
        .body(new ChatCompletionRequest(model, messages, temperature))
        .retrieve()
        .body(ChatCompletionResponse.class));
    // Only failures used to leave a trace, so a silent bot was indistinguishable from a
    // working one in the log. One line per answered request closes that gap.
    log.info("Model {} answered with {} characters", model, answer.length());
    return answer;
  }

  /** Returns false when the wait was interrupted and the request should be abandoned. */
  private boolean sleepBeforeRetry() {
    try {
      Thread.sleep(RETRY_DELAY_MILLIS);
      return true;
    } catch (final InterruptedException ex) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  private String readContent(final ChatCompletionResponse response) {
    final String content =
        response == null || response.choices() == null || response.choices().isEmpty()
            ? null
            : BotUtils.extractContent(response.choices().get(0).message());

    if (StringUtils.isBlank(content)) {
      return EMPTY_RESPONSE;
    }

    return content.trim();
  }

  public record ChatCompletionRequest(String model, List<ChatMessage> messages,
                                      double temperature, int max_tokens) {

    public ChatCompletionRequest(final String model, final List<ChatMessage> messages,
        final double temperature) {
      this(model, messages, temperature, MAX_TOKENS);
    }
  }

  public record ChatMessage(String role, Object content) {

  }

  public record ChatCompletionResponse(List<Choice> choices) {

  }

  public record Choice(ChatMessage message) {

  }

}
