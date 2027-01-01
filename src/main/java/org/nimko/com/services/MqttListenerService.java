package org.nimko.com.services;

import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.nimko.com.config.MqttProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Subscribes to the MQTT topics and keeps the last value of each one in memory. */
@Slf4j
@Service
@RequiredArgsConstructor
public class MqttListenerService {

  public static final String TEMPERATURE_TOPIC = "temp-hum/temperature";
  public static final String HUMIDITY_TOPIC = "temp-hum/humidity";

  public static final String ROOM_TEMPERATURE_TOPIC = "temp-hum/room/temperature";
  public static final String ROOM_HUMIDITY_TOPIC = "temp-hum/room/humidity";
  public static final String ROOM_PRESSURE_TOPIC = "temp-hum/room/pressure";

  private static final int MAX_PAYLOAD_LENGTH = 1000;
  private static final int TIMEOUT_SECONDS = 10;
  private static final int MAX_RECONNECT_DELAY_MS = 30_000;

  private final MqttProperties properties;
  private final Map<String, Reading> lastReadings = new ConcurrentHashMap<>();
  private MqttAsyncClient client;

  public record Reading(String value, Instant receivedAt) {
  }

  public boolean isEnabled() {
    return properties.enabled() && properties.topics() != null && !properties.topics().isEmpty();
  }

  public Optional<Reading> lastReading(final String topic) {
    return Optional.ofNullable(lastReadings.get(topic));
  }

  /**
   * Retries until the first successful connection; after that Paho reconnects by itself.
   */
  @Scheduled(fixedDelay = 30_000)
  public synchronized void connectIfNeeded() {
    if (!isEnabled() || client != null) {
      return;
    }
    MqttAsyncClient candidate = null;
    try {
      candidate = new MqttAsyncClient(properties.url(),
          "family-bot-" + UUID.randomUUID(), new MemoryPersistence());
      candidate.setCallback(callback(candidate));
      candidate.connect(options()).waitForCompletion(TIMEOUT_SECONDS * 1000L);
      client = candidate;
    } catch (final Exception ex) {
      log.warn("Cannot connect to MQTT broker {}: {}", properties.url(), ex.getMessage());
      close(candidate);
    }
  }

  @PreDestroy
  public synchronized void shutdown() {
    close(client);
    client = null;
  }

  void onMessage(final String topic, final byte[] payload) {
    final String value = StringUtils.truncate(
        new String(payload, StandardCharsets.UTF_8).strip(), MAX_PAYLOAD_LENGTH);
    log.info("MQTT message from {}: {}", topic, value);
    lastReadings.put(topic, new Reading(value, Instant.now()));
  }

  private MqttConnectOptions options() {
    final MqttConnectOptions options = new MqttConnectOptions();
    options.setAutomaticReconnect(true);
    options.setCleanSession(true);
    options.setConnectionTimeout(TIMEOUT_SECONDS);
    options.setMaxReconnectDelay(MAX_RECONNECT_DELAY_MS);
    if (StringUtils.isNotBlank(properties.username())) {
      options.setUserName(properties.username());
      options.setPassword(StringUtils.defaultString(properties.password()).toCharArray());
    }
    return options;
  }

  private MqttCallbackExtended callback(final MqttAsyncClient source) {
    return new MqttCallbackExtended() {
      @Override
      public void connectComplete(final boolean reconnect, final String serverUri) {
        subscribe(source);
      }

      @Override
      public void connectionLost(final Throwable cause) {
        log.warn("MQTT connection lost: {}", cause.getMessage());
      }

      @Override
      public void messageArrived(final String topic, final MqttMessage message) {
        // An exception thrown here would make Paho drop the connection.
        try {
          onMessage(topic, message.getPayload());
        } catch (final RuntimeException ex) {
          log.error("Failed to process MQTT message from {}", topic, ex);
        }
      }

      @Override
      public void deliveryComplete(final IMqttDeliveryToken token) {
        // Nothing is published.
      }
    };
  }

  private void subscribe(final MqttAsyncClient source) {
    final String[] topics = properties.topics().toArray(String[]::new);
    try {
      // No waiting here: this runs on a Paho callback thread.
      source.subscribe(topics, new int[topics.length]);
      log.info("Subscribed to MQTT topics: {}", properties.topics());
    } catch (final MqttException ex) {
      log.error("Failed to subscribe to MQTT topics {}", properties.topics(), ex);
    }
  }

  private void close(final MqttAsyncClient target) {
    if (target == null) {
      return;
    }
    try {
      target.disconnectForcibly(0, 1000L);
      target.close(true);
    } catch (final MqttException ex) {
      log.debug("Error while closing MQTT client: {}", ex.getMessage());
    }
  }
}
