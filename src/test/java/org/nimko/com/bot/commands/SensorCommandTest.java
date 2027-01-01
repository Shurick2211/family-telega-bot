package org.nimko.com.bot.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.nimko.com.services.I18nService;
import org.nimko.com.services.MqttListenerService;

class SensorCommandTest {

  private final MqttListenerService mqtt = mock(MqttListenerService.class);
  private final I18nService i18n = mock(I18nService.class);
  private final SensorCommand command = new SensorCommand(mqtt, i18n, ZoneId.of("UTC"));

  @Test
  void showsRoomValuesWhenOutdoorSensorIsSilent() {
    when(mqtt.isEnabled()).thenReturn(true);
    when(mqtt.lastReading(anyString())).thenReturn(Optional.empty());
    when(mqtt.lastReading(MqttListenerService.ROOM_PRESSURE_TOPIC)).thenReturn(Optional.of(
        new MqttListenerService.Reading("998.6", Instant.parse("2027-01-01T10:15:00Z"))));
    when(i18n.getTranslate("bot.sensor.outdoor")).thenReturn("out");
    when(i18n.getTranslate("bot.sensor.unavailable")).thenReturn("off");
    when(i18n.getTranslate("bot.sensor.room")).thenReturn("room");
    when(i18n.getTranslate("bot.sensor.temperature.empty")).thenReturn("no t");
    when(i18n.getTranslate("bot.sensor.humidity.empty")).thenReturn("no h");
    when(i18n.getTranslate("bot.sensor.pressure", "749.0", "01.01 10:15")).thenReturn("p");

    assertEquals("out\noff\n\nroom\nno t\nno h\np", reply());
  }

  @Test
  void reportsUnavailableSensorWithoutAnyValue() {
    when(mqtt.isEnabled()).thenReturn(true);
    when(mqtt.lastReading(anyString())).thenReturn(Optional.empty());
    when(i18n.getTranslate("bot.sensor.unavailable")).thenReturn("off");

    assertEquals("off", reply());
  }

  private String reply() {
    return command.execute("/sensor", false, null, null, 1L, false, null, null, false, 1).text();
  }
}
