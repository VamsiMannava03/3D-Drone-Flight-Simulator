package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ClosedLoop.Sample;
import dronesimulation.model.drones.sensors.BiasedSensor;
import dronesimulation.model.drones.sensors.Sensor;
import dronesimulation.model.drones.sensors.Sensors;
import dronesimulation.model.physics.NoWind;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link WaypointController}, flown on the real physics engine.
 */
public class WaypointControllerTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final Vector3D START = new Vector3D(0, 0, 10);
  private static final Vector3D POINT = new Vector3D(20, 0, 10);

  @Test
  public void fliesToItsPointWithinTheLimitsAndArrives() {
    WaypointController waypoint = new WaypointController(POINT);
    TestDrone drone = new TestDrone(START);
    double arrivedAt = -1;
    List<Sample> flight = ClosedLoop.fly(waypoint, drone, NoWind.INSTANCE, 25);

    for (Sample sample : flight) {
      assertTrue(sample.horizontalSpeed() <= 5.5, "speed " + sample.horizontalSpeed());
      assertTrue(sample.tiltDegrees() <= 30 + 1e-9, "tilt " + sample.tiltDegrees());
      boolean close = sample.distanceTo(POINT) <= WaypointController.DEFAULT_ARRIVAL_DISTANCE;
      boolean slow = sample.velocity().magnitude() <= WaypointController.DEFAULT_ARRIVAL_SPEED;
      if (arrivedAt < 0 && close && slow) {
        arrivedAt = sample.time();
      }
    }
    assertTrue(arrivedAt > 0 && arrivedAt < 6, "arrived at " + arrivedAt + " s");
    assertTrue(flight.getLast().distanceTo(POINT) < 0.01, "keeps holding the point");
    assertTrue(waypoint.hasArrived(drone));
  }

  @Test
  public void arrivingNeedsToBeBothCloseAndSlow() {
    WaypointController waypoint = new WaypointController(POINT);
    TestDrone drone = new TestDrone(START);

    drone.teleport(POINT, new Vector3D(0.6, 0, 0));
    assertFalse(waypoint.hasArrived(drone), "on the point but too fast");
    drone.teleport(new Vector3D(19.4, 0, 10), Vector3D.ZERO);
    assertFalse(waypoint.hasArrived(drone), "still but too far");
    drone.teleport(new Vector3D(20, 0, 10.6), Vector3D.ZERO);
    assertFalse(waypoint.hasArrived(drone), "too far above: the distance is in 3D");
    drone.teleport(POINT, new Vector3D(0, 0, 0.6));
    assertFalse(waypoint.hasArrived(drone), "climbing too fast: the speed is in 3D");
    drone.teleport(new Vector3D(19.5, 0, 10), new Vector3D(0.5, 0, 0));
    assertTrue(waypoint.hasArrived(drone), "exactly at both limits");
    drone.teleport(new Vector3D(20, 0.3, 10.3), new Vector3D(0, -0.3, 0.2));
    assertTrue(waypoint.hasArrived(drone));
  }

  @Test
  public void theArrivalLimitsCanBeChosen() {
    WaypointController strict = new WaypointController(POINT, 0.05, 0.1, ControlGains.DEFAULT);
    TestDrone drone = new TestDrone(new Vector3D(20.1, 0, 10));

    assertFalse(strict.hasArrived(drone));
    assertTrue(new WaypointController(POINT).hasArrived(drone));
    assertEquals(0.05, strict.getArrivalDistance(), 0);
    assertEquals(0.1, strict.getArrivalSpeed(), 0);
  }

  @Test
  public void resetForgetsTheIntegral() {
    WaypointController waypoint = new WaypointController(POINT);
    TestDrone sinking = new TestDrone(POINT, new Vector3D(0, 0, -0.1));
    for (int i = 0; i < 10; i++) {
      waypoint.decide(sinking, DT);
    }

    waypoint.reset();

    double hoverThrottle = TestDrone.MASS * PhysicsConstants.GRAVITY / TestDrone.MAX_THRUST;
    assertEquals(hoverThrottle, waypoint.decide(new TestDrone(POINT), DT).throttle(), 1e-12);
  }

  @Test
  public void keepsItsSettings() {
    WaypointController waypoint = new WaypointController(POINT);

    assertEquals(POINT, waypoint.getTarget());
    assertEquals(Optional.of(POINT), waypoint.target());
    assertSame(ControlGains.DEFAULT, waypoint.getGains());
    assertEquals(0.5, WaypointController.DEFAULT_ARRIVAL_DISTANCE, 0);
    assertEquals(0.5, WaypointController.DEFAULT_ARRIVAL_SPEED, 0);
    assertEquals(0.5, waypoint.getArrivalDistance(), 0);
    assertEquals(0.5, waypoint.getArrivalSpeed(), 0);
  }

  @Test
  public void rejectsInvalidArguments() {
    ControlGains gains = ControlGains.DEFAULT;
    WaypointController waypoint = new WaypointController(POINT);

    assertThrows(NullPointerException.class, () -> new WaypointController(null));
    assertThrows(NullPointerException.class, () -> new WaypointController(POINT, 1, 1, null));
    assertThrows(IllegalArgumentException.class, () -> new WaypointController(POINT, 0, 1, gains));
    assertThrows(IllegalArgumentException.class, () -> new WaypointController(POINT, 1, 0, gains));
    assertThrows(IllegalArgumentException.class,
        () -> new WaypointController(POINT, Double.NaN, 1, gains));
    assertThrows(IllegalArgumentException.class,
        () -> new WaypointController(POINT, 1, Double.POSITIVE_INFINITY, gains));
    assertThrows(NullPointerException.class, () -> waypoint.hasArrived(null));
    assertThrows(NullPointerException.class, () -> waypoint.decide(null, DT));
    assertThrows(IllegalArgumentException.class, () -> waypoint.decide(new TestDrone(START), -1));
  }

  @Test
  public void itFliesThroughItsSensors() {
    assertSame(NavigationSensors.EXACT, new WaypointController(POINT).getSensors());
    NavigationSensors gps = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(1, 0, 0)), Sensors.VELOCITY);
    WaypointController biased = new WaypointController(POINT, 0.5, 0.5, ControlGains.DEFAULT, gps);
    assertSame(gps, biased.getSensors());
    // near the point, where no speed limit hides the bias: 1 m east reads as 1 m closer
    assertEquals(new WaypointController(POINT).decide(new TestDrone(new Vector3D(19, 0, 10)), DT),
        biased.decide(new TestDrone(new Vector3D(18, 0, 10)), DT));
  }

  @Test
  public void itJudgesArrivalOnWhatItsSensorsMeasure() {
    NavigationSensors eastGps = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(1, 0, 0)), Sensors.VELOCITY);
    WaypointController waypoint =
        new WaypointController(POINT, 0.5, 0.5, ControlGains.DEFAULT, eastGps);

    // really at the point, but measured 1 m east of it: not arrived
    assertFalse(waypoint.hasArrived(new TestDrone(POINT)));
    // really 1 m west, measured at the point: arrived
    assertTrue(waypoint.hasArrived(new TestDrone(new Vector3D(19, 0, 10))));

    // still, but a speed sensor reading 0.6 m/s: not arrived
    NavigationSensors drifting = new NavigationSensors(
        Sensors.POSITION, new BiasedSensor(Sensors.VELOCITY, new Vector3D(0, 0.6, 0)));
    assertFalse(new WaypointController(POINT, 0.5, 0.5, ControlGains.DEFAULT, drifting)
        .hasArrived(new TestDrone(POINT)));
  }

  @Test
  public void eachArrivalCheckReadsEachSensorOnce() {
    CountingSensor position = new CountingSensor(Sensors.POSITION);
    CountingSensor velocity = new CountingSensor(Sensors.VELOCITY);
    WaypointController waypoint = new WaypointController(POINT, 0.5, 0.5, ControlGains.DEFAULT,
        new NavigationSensors(position, velocity));
    waypoint.hasArrived(new TestDrone(POINT));
    assertEquals(1, position.reads());
    assertEquals(1, velocity.reads());
    waypoint.hasArrived(new TestDrone(START));
    assertEquals(2, position.reads());
    assertEquals(2, velocity.reads());

    // a parked drone is still measured, and at the point it counts as arrived
    TestDrone parked = new TestDrone(POINT);
    parked.setActive(false);
    assertTrue(waypoint.hasArrived(parked));
    assertEquals(3, position.reads());
    assertEquals(3, velocity.reads());
  }

  @Test
  public void aSensorThatReturnsNullIsReportedByTheArrivalCheck() {
    Sensor broken = d -> null;
    TestDrone drone = new TestDrone(POINT);
    assertEquals("position sensor returned null", assertThrows(NullPointerException.class,
        () -> new WaypointController(POINT, 0.5, 0.5, ControlGains.DEFAULT,
            new NavigationSensors(broken, Sensors.VELOCITY)).hasArrived(drone)).getMessage());
    assertEquals("velocity sensor returned null", assertThrows(NullPointerException.class,
        () -> new WaypointController(POINT, 0.5, 0.5, ControlGains.DEFAULT,
            new NavigationSensors(Sensors.POSITION, broken)).hasArrived(drone)).getMessage());
  }

  @Test
  public void rejectsMissingSensors() {
    assertThrows(NullPointerException.class,
        () -> new WaypointController(POINT, 0.5, 0.5, ControlGains.DEFAULT, null));
    assertThrows(IllegalArgumentException.class, () -> new WaypointController(POINT, 0, 0.5,
        ControlGains.DEFAULT, NavigationSensors.EXACT));
  }
}
