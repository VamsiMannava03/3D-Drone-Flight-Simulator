package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.sensors.BiasedSensor;
import dronesimulation.model.drones.sensors.Sensor;
import dronesimulation.model.drones.sensors.Sensors;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link PositionLoop}: the cascade, the limits and the integral memory. Every expected
 * value is worked out by hand from the default gains (kp = 1, kv = 3, ki = 1, 5 m/s, 2 m/s, 30°).
 */
public class PositionLoopTest {

  private static final double G = PhysicsConstants.GRAVITY;
  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final double M = TestDrone.MASS;
  private static final double T = TestDrone.MAX_THRUST;
  private static final double EPS = 1e-12;
  private static final Vector3D HOME = new Vector3D(0, 0, 10);
  private static final double HOVER_THROTTLE = M * G / T; // 0.4905

  private final PositionLoop loop = PositionLoop.threeAxis(ControlGains.DEFAULT);

  private static double tiltDegrees(ControlCommand command) {
    Vector3D d = command.direction();
    return Math.toDegrees(Math.atan2(Math.hypot(d.x(), d.y()), d.z()));
  }

  /** Asserts that the loop holds a drone at rest on its target exactly: no memory left. */
  private void assertNoMemory(PositionLoop positionLoop) {
    ControlCommand command = positionLoop.command(new TestDrone(HOME), HOME, DT);
    assertEquals(HOVER_THROTTLE, command.throttle(), EPS);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void atTheTargetAndAtRestItCarriesExactlyTheWeight() {
    ControlCommand command = loop.command(new TestDrone(HOME), HOME, DT);

    assertEquals(0.4905, command.throttle(), EPS);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void farBelowTheTargetItClimbsAtTheVerticalSpeedLimit() {
    // desired vz = min(1 * 100, 2) = 2 -> a = 3 * 2 = 6 -> F = 1.5 * (6 + 9.81) = 23.715 N
    ControlCommand command = loop.command(new TestDrone(HOME), new Vector3D(0, 0, 110), DT);

    assertEquals(23.715 / T, command.throttle(), EPS);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void theSameThrustToWeightGivesTheSameThrottleAtAnyMass() {
    TestDrone heavy = new TestDrone(2 * M, 2 * T, HOME, Vector3D.ZERO);

    ControlCommand command = loop.command(heavy, new Vector3D(0, 0, 110), DT);

    assertEquals(23.715 / T, command.throttle(), EPS);
  }

  @Test
  public void farAboveTheTargetItSinksAtTheVerticalSpeedLimit() {
    // desired vz = max(1 * -100, -2) = -2 -> a = 3 * -2 = -6 -> F = 1.5 * (9.81 - 6) = 5.715 N
    ControlCommand command = loop.command(new TestDrone(HOME), new Vector3D(0, 0, -90), DT);

    assertEquals(5.715 / T, command.throttle(), EPS);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void alreadyAtTheSpeedLimitOnTheDiagonalItOnlyCarriesTheWeight() {
    // The cap is on the horizontal speed, not on each axis: 5 m/s toward (1, 1) is the limit
    double v = 5 / Math.sqrt(2);
    TestDrone cruising = new TestDrone(HOME, new Vector3D(v, v, 0));

    ControlCommand command = loop.command(cruising, new Vector3D(110, 110, 10), DT);

    assertEquals(HOVER_THROTTLE, command.throttle(), EPS);
    assertTrue(tiltDegrees(command) < 1e-9, "tilt " + tiltDegrees(command));
  }

  @Test
  public void aParkedDroneGetsTheIdleCommandAndBuildsNoIntegral() {
    // Calling the loop on an idle drone on the ground must not store a push for the take-off
    TestDrone parked = new TestDrone(Vector3D.ZERO);
    parked.setActive(false);
    for (int i = 0; i < 1000; i++) {
      assertSame(ControlCommand.IDLE, loop.command(parked, HOME, DT));
    }

    assertNoMemory(loop);
  }

  @Test
  public void aParkedDroneLeavesAnIntegralItAlreadyHadUnchanged() {
    TestDrone drone = new TestDrone(HOME, new Vector3D(0, 0, -0.1));
    for (int i = 0; i < 10; i++) {
      loop.command(drone, HOME, DT); // the integral grows to 10 * 0.1 * dt = 0.01 m/s^2
    }
    drone.setActive(false);
    for (int i = 0; i < 100; i++) {
      loop.command(drone, HOME, DT);
    }
    drone.setActive(true);
    drone.teleport(HOME, Vector3D.ZERO);

    assertEquals(M * (G + 0.01) / T, loop.command(drone, HOME, DT).throttle(), EPS);
  }

  @Test
  public void aParkedDroneIsStillCheckedForInvalidArguments() {
    TestDrone parked = new TestDrone(HOME);
    parked.setActive(false);

    assertThrows(NullPointerException.class, () -> loop.command(parked, null, DT));
    assertThrows(IllegalArgumentException.class, () -> loop.command(parked, HOME, 0));
  }

  @Test
  public void whenTheWantedUpwardForceIsExactlyZeroTheMotorsAreOff() {
    // kv = 1 and a 9.81 m/s cap: sinking is asked at exactly 9.81 m/s, so a = -g and up = 0 N
    ControlGains gains = new ControlGains(1, 1, 1, 5, 9.81, Math.toRadians(30));
    TestDrone drone = new TestDrone(1, T, new Vector3D(0, 0, 100), Vector3D.ZERO);

    ControlCommand command =
        PositionLoop.threeAxis(gains).command(drone, new Vector3D(5, 0, 0), DT);

    assertEquals(ControlCommand.IDLE, command);
  }

  @Test
  public void theThrottleNeverRoundsAboveOne() {
    // When the left-over thrust is the limit, |push| / maxThrust can round to 1.0000000000000002
    Random random = new Random(7);
    for (int i = 0; i < 20_000; i++) {
      double maxThrust = M * G * (1 + random.nextDouble() * 0.3);
      TestDrone weak = new TestDrone(M, maxThrust, HOME, Vector3D.ZERO);
      Vector3D target = new Vector3D(random.nextGaussian() * 30, random.nextGaussian() * 30, 10);
      PositionLoop fresh = PositionLoop.threeAxis(ControlGains.DEFAULT);

      ControlCommand command = fresh.command(weak, target, DT);

      assertTrue(command.throttle() <= 1);
    }
  }

  @Test
  public void withNoSidewaysPushTheDirectionIsExactlyUp() {
    // Normalizing (0, 0, up) gives z = 0.9999999999999999 for some forces (e.g. 49 N), so the
    // loop must return UP itself; 1.5 kg (14.715 N) happens to normalize exactly
    for (int tenths = 10; tenths <= 100; tenths++) {
      TestDrone drone = new TestDrone(tenths / 10.0, 200, HOME, Vector3D.ZERO);
      assertEquals(Vector3D.UP, loop.command(drone, HOME, DT).direction(), "mass " + tenths);
    }
  }

  @Test
  public void farToTheSideItTiltsExactlyToTheTiltLimit() {
    // desired v = (5, 0, 0) -> a = (15, 0, 0) -> F = (22.5, 0, 14.715) N, more than 30° of tilt
    ControlCommand command = loop.command(new TestDrone(HOME), new Vector3D(110, 0, 10), DT);

    double tilt = Math.toRadians(30);
    assertEquals(30, tiltDegrees(command), 1e-9);
    assertEquals(Math.sin(tilt), command.direction().x(), EPS);
    assertEquals(0, command.direction().y(), 0);
    assertEquals(M * G / Math.cos(tilt) / T, command.throttle(), EPS); // still carries the weight
  }

  @Test
  public void theHorizontalSpeedLimitAppliesToTheDiagonalToo() {
    ControlCommand command = loop.command(new TestDrone(HOME), new Vector3D(100, 100, 10), DT);

    assertEquals(command.direction().x(), command.direction().y(), EPS);
    assertEquals(30, tiltDegrees(command), 1e-9);
  }

  @Test
  public void whenTheMotorsCannotCarryTheWeightItPushesStraightUp() {
    TestDrone weak = new TestDrone(M, 12, HOME, Vector3D.ZERO); // weight 14.715 N > 12 N

    ControlCommand command = loop.command(weak, new Vector3D(50, 0, 20), DT);

    assertEquals(1, command.throttle(), 0);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void sidewaysThrustOnlyGetsWhatIsLeftAfterTheWeight() {
    // 16 N motors: sqrt(16^2 - 14.715^2) = 6.28 N are left, less than the 8.50 N of 30° tilt
    TestDrone drone = new TestDrone(M, 16, HOME, Vector3D.ZERO);

    ControlCommand command = loop.command(drone, new Vector3D(110, 0, 10), DT);

    double weight = M * G;
    double left = Math.sqrt(16 * 16 - weight * weight);
    assertEquals(1, command.throttle(), EPS);
    assertEquals(Math.toDegrees(Math.atan2(left, weight)), tiltDegrees(command), 1e-9);
    assertTrue(tiltDegrees(command) < 30);
  }

  @Test
  public void toDropFasterThanGravityItTurnsTheMotorsOff() {
    // climbing at 2 m/s, target far below: a = 3 * (-2 - 2) = -12 m/s^2, more than g downward
    TestDrone climbing = new TestDrone(HOME, new Vector3D(0, 0, 2));

    ControlCommand command = loop.command(climbing, new Vector3D(0, 0, -90), DT);

    assertEquals(ControlCommand.IDLE, command);
  }

  @Test
  public void theIntegralAddsUpTheRemainingSpeedError() {
    // On target but sinking at 0.1 m/s: a = 3 * 0.1 = 0.3, and the integral grows by 0.1 * dt
    TestDrone sinking = new TestDrone(HOME, new Vector3D(0, 0, -0.1));

    ControlCommand first = loop.command(sinking, HOME, DT);
    ControlCommand second = loop.command(sinking, HOME, DT);

    assertEquals(M * (G + 0.3) / T, first.throttle(), EPS);
    assertEquals(M * 0.1 * DT / T, second.throttle() - first.throttle(), EPS);
  }

  @Test
  public void theIntegralStopsWhileTheTiltIsLimited() {
    TestDrone drone = new TestDrone(HOME);
    for (int i = 0; i < 500; i++) {
      loop.command(drone, new Vector3D(110, 0, 10), DT);
    }

    assertNoMemory(loop);
  }

  @Test
  public void theIntegralStopsWhileTheMotorsAreAtFullPower() {
    // sinking at 2 m/s, target far above: a = 3 * (2 + 2) = 12 -> F = 32.7 N > 30 N
    TestDrone sinking = new TestDrone(HOME, new Vector3D(0, 0, -2));
    for (int i = 0; i < 100; i++) {
      assertEquals(1, loop.command(sinking, new Vector3D(0, 0, 110), DT).throttle(), 0);
    }

    assertNoMemory(loop);
  }

  @Test
  public void theIntegralStopsWhileTheMotorsAreOff() {
    TestDrone climbing = new TestDrone(HOME, new Vector3D(0, 0, 2));
    for (int i = 0; i < 100; i++) {
      loop.command(climbing, new Vector3D(0, 0, -90), DT);
    }

    assertNoMemory(loop);
  }

  @Test
  public void resetForgetsTheIntegral() {
    TestDrone sinking = new TestDrone(HOME, new Vector3D(0, 0, -0.1));
    for (int i = 0; i < 10; i++) {
      loop.command(sinking, HOME, DT);
    }
    ControlCommand remembered = loop.command(new TestDrone(HOME), HOME, DT);
    assertNotEquals(HOVER_THROTTLE, remembered.throttle(), EPS);

    loop.reset();

    assertNoMemory(loop);
  }

  @Test
  public void theVerticalOnlyLoopIgnoresWhereTheDroneIsSideways() {
    PositionLoop vertical = PositionLoop.verticalOnly(ControlGains.DEFAULT);
    TestDrone drifting = new TestDrone(new Vector3D(5, -3, 10), new Vector3D(2, 1, 0));

    for (int i = 0; i < 10; i++) {
      ControlCommand command = vertical.command(drifting, HOME, DT);
      assertEquals(HOVER_THROTTLE, command.throttle(), EPS);
      assertEquals(Vector3D.UP, command.direction());
    }
    assertNoMemory(vertical);
  }

  @Test
  public void itOnlyReadsTheDrone() {
    TestDrone drone = new TestDrone(HOME, new Vector3D(1, 2, 3));

    loop.command(drone, new Vector3D(110, 0, 10), DT);
    loop.command(drone, HOME, DT);

    assertEquals(0, drone.changes());
    assertEquals(HOME, drone.getPosition());
  }

  @Test
  public void keepsItsGains() {
    assertSame(ControlGains.DEFAULT, loop.getGains());
  }

  @Test
  public void rejectsMissingArgumentsAndAnInvalidStepWithoutRemembering() {
    TestDrone sinking = new TestDrone(HOME, new Vector3D(0, 0, -0.1));

    assertThrows(NullPointerException.class, () -> PositionLoop.threeAxis(null));
    assertThrows(NullPointerException.class, () -> loop.command(null, HOME, DT));
    assertThrows(NullPointerException.class, () -> loop.command(sinking, null, DT));
    assertThrows(IllegalArgumentException.class, () -> loop.command(sinking, HOME, 0));
    assertThrows(IllegalArgumentException.class, () -> loop.command(sinking, HOME, -DT));
    assertThrows(IllegalArgumentException.class, () -> loop.command(sinking, HOME, Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> loop.command(sinking, HOME, Double.POSITIVE_INFINITY));

    assertNoMemory(loop);
  }

  @Test
  public void byDefaultItReadsTheDroneThroughExactSensors() {
    assertSame(NavigationSensors.EXACT, PositionLoop.threeAxis(ControlGains.DEFAULT).getSensors());
    assertSame(NavigationSensors.EXACT,
        PositionLoop.verticalOnly(ControlGains.DEFAULT).getSensors());
    NavigationSensors sensors = new NavigationSensors(Sensors.POSITION, Sensors.VELOCITY);
    assertSame(sensors, PositionLoop.threeAxis(ControlGains.DEFAULT, sensors).getSensors());
    assertSame(sensors, PositionLoop.verticalOnly(ControlGains.DEFAULT, sensors).getSensors());
  }

  @Test
  public void aBiasedPositionReadingMakesItFlyFromWhereItThinksItIs() {
    // a GPS that reads 1 m east: the same two commands as for a drone really 1 m east
    PositionLoop biased = PositionLoop.threeAxis(ControlGains.DEFAULT, new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(1, 0, 0)), Sensors.VELOCITY));
    PositionLoop exact = PositionLoop.threeAxis(ControlGains.DEFAULT);
    Vector3D velocity = new Vector3D(0.3, 0, 0.1);
    TestDrone here = new TestDrone(new Vector3D(0, 0, 10), velocity);
    TestDrone east = new TestDrone(new Vector3D(1, 0, 10), velocity);
    for (int step = 0; step < 2; step++) {
      assertEquals(exact.command(east, HOME, DT), biased.command(here, HOME, DT), "step " + step);
    }
  }

  @Test
  public void aBiasedVelocityReadingIsUsedOnAllThreeAxes() {
    // a still drone whose speed sensor reads b gets the commands for a drone really moving at b
    Vector3D bias = new Vector3D(0.5, -0.3, -0.2);
    PositionLoop biased = PositionLoop.threeAxis(ControlGains.DEFAULT, new NavigationSensors(
        Sensors.POSITION, new BiasedSensor(Sensors.VELOCITY, bias)));
    PositionLoop exact = PositionLoop.threeAxis(ControlGains.DEFAULT);
    TestDrone still = new TestDrone(new Vector3D(1, 1, 9));
    TestDrone moving = new TestDrone(new Vector3D(1, 1, 9), bias);
    for (int step = 0; step < 2; step++) {
      assertEquals(exact.command(moving, HOME, DT), biased.command(still, HOME, DT),
          "step " + step);
    }
  }

  @Test
  public void itReadsEachSensorOncePerCommandAndNotWhenParked() {
    CountingSensor position = new CountingSensor(Sensors.POSITION);
    CountingSensor velocity = new CountingSensor(Sensors.VELOCITY);
    PositionLoop counted =
        PositionLoop.threeAxis(ControlGains.DEFAULT, new NavigationSensors(position, velocity));
    TestDrone drone = new TestDrone(new Vector3D(2, 0, 8));

    counted.command(drone, HOME, DT);
    assertEquals(1, position.reads());
    assertEquals(1, velocity.reads());

    drone.setActive(false);
    counted.command(drone, HOME, DT);
    assertEquals(1, position.reads(), "a parked drone is not measured");
    assertEquals(1, velocity.reads());
  }

  @Test
  public void theVerticalOnlyLoopUsesOnlyTheHeightFromItsSensors() {
    TestDrone drone = new TestDrone(new Vector3D(0, 0, 9), new Vector3D(0, 0, 0.2));
    ControlCommand exact = PositionLoop.verticalOnly(ControlGains.DEFAULT).command(drone, HOME, DT);

    // sideways errors in both readings change nothing
    PositionLoop sideways = PositionLoop.verticalOnly(ControlGains.DEFAULT, new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(5, -3, 0)),
        new BiasedSensor(Sensors.VELOCITY, new Vector3D(2, 2, 0))));
    assertEquals(exact, sideways.command(drone, HOME, DT));

    // a height error does: it flies as if 0.5 m higher
    PositionLoop higher = PositionLoop.verticalOnly(ControlGains.DEFAULT, new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(0, 0, 0.5)), Sensors.VELOCITY));
    TestDrone raised = new TestDrone(new Vector3D(0, 0, 9.5), new Vector3D(0, 0, 0.2));
    assertEquals(PositionLoop.verticalOnly(ControlGains.DEFAULT).command(raised, HOME, DT),
        higher.command(drone, HOME, DT));
  }

  @Test
  public void theVerticalOnlyLoopUsesTheVerticalSpeedFromItsSensor() {
    PositionLoop biased = PositionLoop.verticalOnly(ControlGains.DEFAULT, new NavigationSensors(
        Sensors.POSITION, new BiasedSensor(Sensors.VELOCITY, new Vector3D(0, 0, 0.3))));
    TestDrone drone = new TestDrone(new Vector3D(0, 0, 9), new Vector3D(0, 0, 0.2));
    TestDrone faster = new TestDrone(new Vector3D(0, 0, 9), new Vector3D(0, 0, 0.5));
    assertEquals(PositionLoop.verticalOnly(ControlGains.DEFAULT).command(faster, HOME, DT),
        biased.command(drone, HOME, DT));
  }

  @Test
  public void theVerticalOnlyLoopAlsoReadsEachSensorOncePerCommand() {
    CountingSensor position = new CountingSensor(Sensors.POSITION);
    CountingSensor velocity = new CountingSensor(Sensors.VELOCITY);
    PositionLoop counted =
        PositionLoop.verticalOnly(ControlGains.DEFAULT, new NavigationSensors(position, velocity));
    TestDrone drone = new TestDrone(new Vector3D(2, 0, 8));

    counted.command(drone, HOME, DT);
    assertEquals(1, position.reads());
    assertEquals(1, velocity.reads());

    drone.setActive(false);
    counted.command(drone, HOME, DT);
    assertEquals(1, position.reads(), "a parked drone is not measured");
    assertEquals(1, velocity.reads());
  }

  @Test
  public void aSensorThatReturnsNullIsReportedByName() {
    Sensor broken = d -> null;
    TestDrone drone = new TestDrone(HOME);
    assertEquals("position sensor returned null", assertThrows(NullPointerException.class,
        () -> PositionLoop.threeAxis(ControlGains.DEFAULT,
            new NavigationSensors(broken, Sensors.VELOCITY)).command(drone, HOME, DT))
        .getMessage());
    assertEquals("velocity sensor returned null", assertThrows(NullPointerException.class,
        () -> PositionLoop.verticalOnly(ControlGains.DEFAULT,
            new NavigationSensors(Sensors.POSITION, broken)).command(drone, HOME, DT))
        .getMessage());
  }

  @Test
  public void rejectsMissingSensors() {
    assertEquals("sensors must not be null", assertThrows(NullPointerException.class,
        () -> PositionLoop.threeAxis(ControlGains.DEFAULT, null)).getMessage());
    assertEquals("sensors must not be null", assertThrows(NullPointerException.class,
        () -> PositionLoop.verticalOnly(ControlGains.DEFAULT, null)).getMessage());
  }
}
