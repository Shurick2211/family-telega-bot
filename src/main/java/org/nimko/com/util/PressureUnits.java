package org.nimko.com.util;

import java.util.Locale;

public final class PressureUnits {

  private static final double MMHG_PER_HPA = 0.750062;

  private PressureUnits() {
  }

  /** Converts the sensor payload in hPa to mmHg; a non-numeric payload is returned as is. */
  public static String hpaToMmHg(final String hpa) {
    try {
      return String.format(Locale.ROOT, "%.1f", Double.parseDouble(hpa) * MMHG_PER_HPA);
    } catch (final NumberFormatException ex) {
      return hpa;
    }
  }
}
