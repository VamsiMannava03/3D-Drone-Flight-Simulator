package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ControlCommand}.
 */
public class ControlCommandTest {

  private static final double EPS = 1e-12;

  @Test
  public void keepsAValidThrottleAndDirection() {
    ControlCommand command = new ControlCommand(0.49, Vector3D.UP);

    assertEquals(0.49, command.throttle(), 0);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void acceptsTheThrottleLimits() {
    assertEquals(0, new ControlCommand(0, Vector3D.UP).throttle(), 0);
    assertEquals(1, new ControlCommand(1, Vector3D.UP).throttle(), 0);
  }

  @Test
  public void normalizesTheDirection() {
    ControlCommand up = new ControlCommand(0.5, new Vector3D(0, 0, 5));
    ControlCommand tilted = new ControlCommand(0.5, new Vector3D(3, 4, 0));

    assertEquals(Vector3D.UP, up.direction());
    assertEquals(0.6, tilted.direction().x(), EPS);
    assertEquals(0.8, tilted.direction().y(), EPS);
    assertEquals(1, tilted.direction().magnitude(), EPS);
  }

  @Test
  public void keepsTheDirectionOfVeryLargeAndVerySmallVectors() {
    // Both used to fail: 1e308 became the zero vector and 1e-200 was rejected as zero
    ControlCommand huge = new ControlCommand(0.5, new Vector3D(1e308, 0, 0));
    ControlCommand tiny = new ControlCommand(0.5, new Vector3D(0, -1e-200, 0));

    assertEquals(new Vector3D(1, 0, 0), huge.direction());
    assertEquals(new Vector3D(0, -1, 0), tiny.direction());
  }

  @Test
  public void rejectsThrottleOutsideZeroToOne() {
    assertThrows(IllegalArgumentException.class, () -> new ControlCommand(-0.01, Vector3D.UP));
    assertThrows(IllegalArgumentException.class, () -> new ControlCommand(1.01, Vector3D.UP));
  }

  @Test
  public void rejectsThrottleThatIsNotFinite() {
    assertThrows(IllegalArgumentException.class, () -> new ControlCommand(Double.NaN, Vector3D.UP));
    assertThrows(IllegalArgumentException.class,
        () -> new ControlCommand(Double.POSITIVE_INFINITY, Vector3D.UP));
  }

  @Test
  public void rejectsANullOrZeroDirection() {
    assertThrows(NullPointerException.class, () -> new ControlCommand(0.5, null));
    assertThrows(IllegalArgumentException.class, () -> new ControlCommand(0.5, Vector3D.ZERO));
    assertThrows(IllegalArgumentException.class,
        () -> new ControlCommand(0.5, new Vector3D(-0.0, 0, 0)));
  }

  @Test
  public void idleMeansMotorsOffPointingUp() {
    assertEquals(0, ControlCommand.IDLE.throttle(), 0);
    assertEquals(Vector3D.UP, ControlCommand.IDLE.direction());
  }
}
