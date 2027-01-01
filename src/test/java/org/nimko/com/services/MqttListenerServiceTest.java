package org.nimko.com.services;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.nimko.com.config.MqttProperties;

class MqttListenerServiceTest {

  @Test
  void disabledOrWithoutTopicsDoesNothing() {
    final MqttListenerService disabled = service(false, List.of("a"));
    final MqttListenerService noTopics = service(true, List.of());

    assertFalse(disabled.isEnabled());
    assertFalse(noTopics.isEnabled());
    assertDoesNotThrow(disabled::connectIfNeeded);
    assertDoesNotThrow(noTopics::connectIfNeeded);
  }

  @Test
  void keepsLastValuePerTopic() {
    final MqttListenerService service = service(true, List.of("a"));

    service.onMessage("a", bytes("1"));
    service.onMessage("a", bytes(" 23.5\n"));

    assertEquals("23.5", service.lastReading("a").orElseThrow().value());
    assertTrue(service.lastReading("b").isEmpty());
  }

  @Test
  void truncatesLongPayload() {
    final MqttListenerService service = service(true, List.of("a"));

    service.onMessage("a", bytes("x".repeat(5000)));

    assertEquals(1000, service.lastReading("a").orElseThrow().value().length());
  }

  @Test
  void unavailableBrokerIsNotFatal() {
    final MqttListenerService service = service(true, List.of("a"));

    assertDoesNotThrow(service::connectIfNeeded);
    assertDoesNotThrow(service::shutdown);
  }

  private static byte[] bytes(final String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static MqttListenerService service(final boolean enabled, final List<String> topics) {
    // Port 1 is never a broker.
    return new MqttListenerService(
        new MqttProperties(enabled, "tcp://127.0.0.1:1", "u", "p", topics));
  }
}
