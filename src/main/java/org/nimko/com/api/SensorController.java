package org.nimko.com.api;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.nimko.com.services.MqttListenerService;
import org.nimko.com.util.PressureUnits;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public data of the home sensors for the widget on the /hello page. */
@RestController
public class SensorController {

  private static final Duration MAX_AGE = Duration.ofMinutes(10);
  private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("dd.MM HH:mm");

  private final MqttListenerService mqttListenerService;
  private final ZoneId zoneId;
  private final Clock clock;

  @Autowired
  public SensorController(final MqttListenerService mqttListenerService, final ZoneId appZoneId) {
    this(mqttListenerService, appZoneId, Clock.systemUTC());
  }

  SensorController(final MqttListenerService mqttListenerService, final ZoneId zoneId,
      final Clock clock) {
    this.mqttListenerService = mqttListenerService;
    this.zoneId = zoneId;
    this.clock = clock;
  }

  public record Value(String value, String time) {
  }

  /** A field is null when there is no fresh value. */
  public record Outdoor(Value temperature, Value humidity) {
  }

  /** A field is null when there is no fresh value. */
  public record Room(Value temperature, Value humidity, Value pressure) {
  }

  public record SensorData(Outdoor outdoor, Room room) {
  }

  @GetMapping("/api/sensor")
  public SensorData sensor() {
    return new SensorData(
        new Outdoor(fresh(MqttListenerService.TEMPERATURE_TOPIC),
            fresh(MqttListenerService.HUMIDITY_TOPIC)),
        new Room(fresh(MqttListenerService.ROOM_TEMPERATURE_TOPIC),
            fresh(MqttListenerService.ROOM_HUMIDITY_TOPIC),
            inMmHg(fresh(MqttListenerService.ROOM_PRESSURE_TOPIC))));
  }

  private static Value inMmHg(final Value hpa) {
    return hpa == null ? null : new Value(PressureUnits.hpaToMmHg(hpa.value()), hpa.time());
  }

  private Value fresh(final String topic) {
    final Instant oldest = clock.instant().minus(MAX_AGE);
    return mqttListenerService.lastReading(topic)
        .filter(reading -> !reading.receivedAt().isBefore(oldest))
        .map(reading -> new Value(reading.value(),
            TIME_FORMAT.format(reading.receivedAt().atZone(zoneId))))
        .orElse(null);
  }
}
