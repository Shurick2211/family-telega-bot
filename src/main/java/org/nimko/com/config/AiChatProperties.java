package org.nimko.com.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.apache.commons.lang3.StringUtils;

@ConfigurationProperties(prefix = "ai")
public record AiChatProperties(
    String apiBaseUrl,
    String apiKey,
    String apiKeySecondary,
    boolean enableSecondary,
    String defaultModel,
    String systemPrompt,
    Local local) {

  public record Local(String baseUrl, String model) {
  }

  public boolean isConfigured() {
    final boolean baseConfigured = StringUtils.isNotBlank(apiBaseUrl)
        && StringUtils.isNotBlank(apiKey)
        && StringUtils.isNotBlank(defaultModel);
    if (!baseConfigured) {
      return false;
    }
    return !enableSecondary || StringUtils.isNotBlank(apiKeySecondary);
  }
}
