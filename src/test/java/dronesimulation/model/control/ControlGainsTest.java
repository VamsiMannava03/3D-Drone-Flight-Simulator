package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ControlGains}.
 */
public class ControlGainsTest {

  private static final double TILT = Math.toRadians(30);

  @Test
  public void defaultGainsAreTheTunedOnes() {
    ControlGains gains = ControlGains.DEFAULT;

    assertEquals(1.0, gains.positionGain(), 0);
    assertEquals(3.0, gains.velocityGain(), 0);
    assertEquals(1.0, gains.integralGain(), 0);
    assertEquals(5.0, gains.maxHorizontalSpeed(), 0);
    assertEquals(2.0, gains.maxVerticalSpeed(), 0);
    assertEquals(TILT, gains.maxTilt(), 0);
  }

  @Test
  public void anIntegralGainOfZeroIsAllowed() {
    assertDoesNotThrow(() -> new ControlGains(1, 3, 0, 5, 2, TILT));
  }

  @Test
  public void rejectsGainsAndSpeedsThatAreNotPositive() {
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(0, 3, 1, 5, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 0, 1, 5, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, -0.1, 5, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, 1, 0, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, 1, 5, -2, TILT));
  }

  @Test
  public void rejectsValuesThatAreNotFinite() {
    double nan = Double.NaN;
    double inf = Double.POSITIVE_INFINITY;
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(nan, 3, 1, 5, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, inf, 1, 5, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, nan, 5, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, 1, inf, 2, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, 1, 5, nan, TILT));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, 1, 5, 2, nan));
  }

  @Test
  public void theTiltLimitMustBeBetweenZeroAndNinetyDegrees() {
    double right = Math.PI / 2;
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, 1, 5, 2, 0));
    assertThrows(IllegalArgumentException.class, () -> new ControlGains(1, 3, 1, 5, 2, right));
    assertDoesNotThrow(() -> new ControlGains(1, 3, 1, 5, 2, Math.toRadians(89)));
  }
}
