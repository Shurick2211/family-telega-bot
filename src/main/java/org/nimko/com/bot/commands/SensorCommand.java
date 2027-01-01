package org.nimko.com.bot.commands;

import static org.nimko.com.services.MqttListenerService.HUMIDITY_TOPIC;
import static org.nimko.com.services.MqttListenerService.ROOM_HUMIDITY_TOPIC;
import static org.nimko.com.services.MqttListenerService.ROOM_PRESSURE_TOPIC;
import static org.nimko.com.services.MqttListenerService.ROOM_TEMPERATURE_TOPIC;
import static org.nimko.com.services.MqttListenerService.TEMPERATURE_TOPIC;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.nimko.com.bot.dto.ReplyData;
import org.nimko.com.bot.messenger.IncomingMessage;
import org.nimko.com.services.I18nService;
import org.nimko.com.services.MqttListenerService;
import org.nimko.com.util.PressureUnits;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

@Service
@Order(1)
@RequiredArgsConstructor
public class SensorCommand implements CommandProcess {

  private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("dd.MM HH:mm");

  private static final List<Metric> OUTDOOR = List.of(
      new Metric("bot.sensor.temperature", TEMPERATURE_TOPIC),
      new Metric("bot.sensor.humidity", HUMIDITY_TOPIC));
  private static final List<Metric> ROOM = List.of(
      new Metric("bot.sensor.temperature", ROOM_TEMPERATURE_TOPIC),
      new Metric("bot.sensor.humidity", ROOM_HUMIDITY_TOPIC),
      new Metric("bot.sensor.pressure", ROOM_PRESSURE_TOPIC));

  private record Metric(String key, String topic) {
  }

  private final MqttListenerService mqttListenerService;
  private final I18nService i18nService;
  private final ZoneId appZoneId;

  @Override
  public boolean isCommand(final String command) {
    return "/sensor".equals(command);
  }

  @Override
  public ReplyData execute(final String normalizedText, final boolean hasPhoto,
      final byte[] imageBytes, final IncomingMessage message, final Long chatId,
      final boolean hasVoice, final byte[] rawAudioBytes,
      final byte[] extractedAudioFromVideoBytes, final boolean groupChat, final int messageId) {
    if (!mqttListenerService.isEnabled() || (hasNoReadings(OUTDOOR) && hasNoReadings(ROOM))) {
      return new ReplyData(i18nService.getTranslate("bot.sensor.unavailable"), false);
    }
    final String text = block("bot.sensor.outdoor", OUTDOOR)
        + "\n\n" + block("bot.sensor.room", ROOM);
    return new ReplyData(text, false);
  }

  private String block(final String titleKey, final List<Metric> metrics) {
    final String body = hasNoReadings(metrics)
        ? i18nService.getTranslate("bot.sensor.unavailable")
        : metrics.stream().map(this::line).collect(Collectors.joining("\n"));
    return i18nService.getTranslate(titleKey) + "\n" + body;
  }

  private boolean hasNoReadings(final List<Metric> metrics) {
    return metrics.stream()
        .allMatch(metric -> mqttListenerService.lastReading(metric.topic()).isEmpty());
  }

  private static String value(final Metric metric, final String raw) {
    return ROOM_PRESSURE_TOPIC.equals(metric.topic()) ? PressureUnits.hpaToMmHg(raw) : raw;
  }

  private String line(final Metric metric) {
    return mqttListenerService.lastReading(metric.topic())
        .map(reading -> i18nService.getTranslate(metric.key(), value(metric, reading.value()),
            TIME_FORMAT.format(reading.receivedAt().atZone(appZoneId))))
        .orElseGet(() -> i18nService.getTranslate(metric.key() + ".empty"));
  }
}
