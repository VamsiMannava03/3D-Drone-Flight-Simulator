package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.StandardAtmosphere;
import org.junit.jupiter.api.Test;

/** The inner loop on its own: each of its rules, one drone state at a time. */
public class WingLoopTest {

  private static final FixedWingGains GAINS = FixedWingGains.DEFAULT;
  private static final double STALL =
      TestPlane.WING.stallSpeed(TestPlane.MASS, new StandardAtmosphere().densityAt(30));

  private static TestPlane flying(Vector3D velocity) {
    Vector3D at = new Vector3D(0, 0, 30);
    return new TestPlane(at).flying(at, velocity);
  }

  private static ControlCommand command(TestPlane plane, double course, double climbRate,
      double airspeed) {
    return WingLoop.command(plane, AirData.CALM, GAINS, course, 0, climbRate, airspeed);
  }

  @Test
  public void belowOneMetrePerSecondOfAirspeedItGoesFullThrottleTowardTheCourse() {
    ControlCommand command = command(flying(new Vector3D(0.5, 0, 0)), 1, 0, 15);
    assertEquals(new ControlCommand(1, new Vector3D(Math.cos(1), Math.sin(1), 0)), command);
    assertNotEquals(command, command(flying(new Vector3D(1, 0, 0)), 1, 0, 15),
        "from 1 m/s the wing flies it");
  }

  @Test
  public void inAVerticalDiveItPullsOutTowardTheCourse() {
    for (double course : new double[] {0, Math.PI / 2, Math.PI}) {
      Vector3D nose = command(flying(new Vector3D(0, 0, -15)), course, 0, 15).direction();
      Vector3D toCourse = new Vector3D(Math.cos(course), Math.sin(course), 0);
      Vector3D flat = new Vector3D(nose.x(), nose.y(), 0);
      assertTrue(flat.dot(toCourse) > 0, "nose leans toward the course: " + nose);
      assertEquals(0, flat.cross(toCourse).magnitude(), 1e-9, "and only toward it: " + nose);
    }
  }

  @Test
  public void belowOnePointThreeStallSpeedsItDoesNotClimbButMaySink() {
    TestPlane slow = flying(new Vector3D(1.29 * STALL, 0, 0));
    assertEquals(command(slow, 0, 0, 15), command(slow, 0, 3, 15), "no climb");
    assertNotEquals(command(slow, 0, 0, 15), command(slow, 0, -1, 15), "a sink is kept");
    TestPlane fast = flying(new Vector3D(1.31 * STALL, 0, 0));
    assertNotEquals(command(fast, 0, 0, 15), command(fast, 0, 3, 15), "above it, it climbs");
  }

  @Test
  public void itNeverAimsBelowOnePointFourThreeStallSpeeds() {
    TestPlane plane = flying(new Vector3D(15, 0, 0));
    ControlCommand atFloor = command(plane, 0, 0, 1.43 * STALL);
    assertEquals(atFloor, command(plane, 0, 0, 0));
    assertEquals(atFloor, command(plane, 0, 0, STALL));
    assertNotEquals(atFloor, command(plane, 0, 0, 1.44 * STALL), "above the floor it is kept");
  }

  @Test
  public void atItsAngleLimitAndStillSlowItGoesFullThrottle() {
    // a hard turn the wing cannot carry at this speed: the angle is capped and only thrust helps
    TestPlane plane = flying(new Vector3D(1.2 * STALL, 0, 0));
    ControlCommand command = command(plane, Math.PI / 2, 0, 15);
    double angle = PlaneFlight.angleBetween(command.direction(), plane.getVelocity());
    assertEquals(0.8 * TestPlane.WING.stallAngle(), angle, 1e-9);
    assertEquals(1, command.throttle());
  }

  @Test
  public void angleBetweenTurnsTheShortWayRound() {
    double deg = Math.PI / 180;
    assertEquals(20 * deg, WingLoop.angleBetween(170 * deg, -170 * deg), 1e-12);
    assertEquals(-20 * deg, WingLoop.angleBetween(-170 * deg, 170 * deg), 1e-12);
    assertEquals(30 * deg, WingLoop.angleBetween(10 * deg, 40 * deg), 1e-12);
    assertEquals(0, WingLoop.angleBetween(0, 4 * Math.PI), 1e-12);
  }
}
