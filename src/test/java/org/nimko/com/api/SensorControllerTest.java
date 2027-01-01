package org.nimko.com.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.nimko.com.services.MqttListenerService;

class SensorControllerTest {

  private static final Instant NOW = Instant.parse("2027-01-01T12:00:00Z");

  private final MqttListenerService mqtt = mock(MqttListenerService.class);
  private final SensorController controller =
      new SensorController(mqtt, ZoneOffset.UTC, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void returnsFreshValueAndHidesStaleOne() {
    when(mqtt.lastReading(MqttListenerService.TEMPERATURE_TOPIC))
        .thenReturn(reading("-3.5", NOW.minusSeconds(600)));
    when(mqtt.lastReading(MqttListenerService.HUMIDITY_TOPIC))
        .thenReturn(reading("40", NOW.minusSeconds(601)));

    final SensorController.SensorData data = controller.sensor();

    assertEquals(new SensorController.Value("-3.5", "01.01 11:50"), data.outdoor().temperature());
    assertNull(data.outdoor().humidity());
    assertNull(data.room().pressure());
  }

  private static Optional<MqttListenerService.Reading> reading(final String value,
      final Instant at) {
    return Optional.of(new MqttListenerService.Reading(value, at));
  }
}
