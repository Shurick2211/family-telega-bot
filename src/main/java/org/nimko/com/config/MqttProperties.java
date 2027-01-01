package org.nimko.com.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mqtt")
public record MqttProperties(
    boolean enabled,
    String url,
    String username,
    String password,
    List<String> topics) {
}
