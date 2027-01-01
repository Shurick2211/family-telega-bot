package org.nimko.com.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PressureUnitsTest {

  @Test
  void convertsNumbersAndKeepsTheRest() {
    assertEquals("749.0", PressureUnits.hpaToMmHg("998.6"));
    assertEquals("760.0", PressureUnits.hpaToMmHg("1013.25"));
    assertEquals("n/a", PressureUnits.hpaToMmHg("n/a"));
  }
}
