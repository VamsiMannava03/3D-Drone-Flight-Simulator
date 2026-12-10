package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ClosedLoop.Sample;
import dronesimulation.model.drones.sensors.BiasedSensor;
import dronesimulation.model.drones.sensors.NoisySensor;
import dronesimulation.model.drones.sensors.Sensors;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.NoWind;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Flights on the real physics engine with measurement errors: biased and noisy sensors in the
 * hover, altitude-hold and waypoint controllers.
 */
public class SensorFlightTest {

  private static final Vector3D POINT = new Vector3D(0, 0, 10);
  private static final ConstantWind EAST_WIND = new ConstantWind(new Vector3D(5, 0, 0));

  private static NavigationSensors noisy(double sigma, long seed) {
    Random random = new Random(seed);
    return new NavigationSensors(new NoisySensor(Sensors.POSITION, sigma, random),
        new NoisySensor(Sensors.VELOCITY, sigma, random));
  }

  private static double worstAfter(List<Sample> flight, double time, Vector3D point) {
    return flight.stream().filter(s -> s.time() > time).mapToDouble(s -> s.distanceTo(point))
        .max().orElseThrow();
  }

  @Test
  public void withAGpsReadingOneMetreEastItHoversOneMetreWest() {
    NavigationSensors gps = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(1, 0, 0)), Sensors.VELOCITY);
    HoverController hover = new HoverController(POINT, ControlGains.DEFAULT, gps);

    List<Sample> flight = ClosedLoop.fly(hover, new TestDrone(POINT), NoWind.INSTANCE, 20);

    Vector3D whereItThinks = new Vector3D(-1, 0, 10);
    assertTrue(flight.getLast().distanceTo(whereItThinks) < 0.01, "" + flight.getLast());
    assertTrue(ClosedLoop.settleTime(flight, whereItThinks, 0.05) <= 2.5, "1.96 s, measured");
  }

  @Test
  public void withNoisySensorsItStillHoldsItsPointInAStrongWind() {
    HoverController hover = new HoverController(POINT, ControlGains.DEFAULT, noisy(0.05, 1));

    List<Sample> flight = ClosedLoop.fly(hover, new TestDrone(POINT), EAST_WIND, 30);

    // measured: 1.1 cm for this seed, 2.6 cm at worst over seeds 1 to 30
    assertTrue(worstAfter(flight, 10, POINT) < 0.03);
    double tilt = flight.stream().mapToDouble(Sample::tiltDegrees).max().orElseThrow();
    // measured: 6.5 degrees for this seed, 6.7 at worst over seeds 1 to 30
    assertTrue(tilt < 10, "the noise shakes the thrust direction: " + tilt);
  }

  @Test
  public void theSameSeedGivesTheSameNoisyFlight() {
    List<Sample> first = ClosedLoop.fly(new HoverController(POINT, ControlGains.DEFAULT,
        noisy(0.05, 7)), new TestDrone(POINT), NoWind.INSTANCE, 5);
    List<Sample> second = ClosedLoop.fly(new HoverController(POINT, ControlGains.DEFAULT,
        noisy(0.05, 7)), new TestDrone(POINT), NoWind.INSTANCE, 5);
    List<Sample> exact =
        ClosedLoop.fly(new HoverController(POINT), new TestDrone(POINT), NoWind.INSTANCE, 5);

    assertEquals(first, second);
    assertNotEquals(exact, first, "the noise really reaches the controller");
  }

  @Test
  public void withAnAltimeterReadingHalfAMetreHighItHoldsHalfAMetreLow() {
    NavigationSensors altimeter = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(0, 0, 0.5)), Sensors.VELOCITY);
    AltitudeHoldController hold = new AltitudeHoldController(10, ControlGains.DEFAULT, altimeter);

    List<Sample> flight =
        ClosedLoop.fly(hold, new TestDrone(new Vector3D(3, 4, 10)), NoWind.INSTANCE, 20);

    Vector3D last = flight.getLast().position();
    assertEquals(9.5, last.z(), 0.01);
    assertEquals(3, last.x(), 0, "it leaves the sideways position alone");
    assertEquals(4, last.y(), 0);
  }

  @Test
  public void withAGpsReadingOneMetreEastItSettlesOneMetreShortAndCountsAsArrived() {
    Vector3D target = new Vector3D(10, 0, 10);
    NavigationSensors gps = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(1, 0, 0)), Sensors.VELOCITY);
    WaypointController waypoint =
        new WaypointController(target, 0.5, 0.5, ControlGains.DEFAULT, gps);
    TestDrone drone = new TestDrone(POINT);

    ClosedLoop.fly(waypoint, drone, NoWind.INSTANCE, 20);

    assertTrue(waypoint.hasArrived(drone));
    // it first counts as arrived at 3.03 s at x 8.66 m, and settles at 8.998 m
    assertEquals(9, drone.getPosition().x(), 0.05);
  }

  @Test
  public void withAVelocitySensorReadingHalfAMetrePerSecondEastItStandsHalfAMetreWest() {
    NavigationSensors speedometer = new NavigationSensors(
        Sensors.POSITION, new BiasedSensor(Sensors.VELOCITY, new Vector3D(0.5, 0, 0)));
    HoverController hover = new HoverController(POINT, ControlGains.DEFAULT, speedometer);

    List<Sample> flight = ClosedLoop.fly(hover, new TestDrone(POINT), EAST_WIND, 60);

    // positionGain 1 /s: it stands 0.5 / 1 = 0.5 m west, still, and the integral leaves it there
    assertEquals(-0.5, flight.getLast().position().x(), 1e-6);
    assertEquals(0, flight.getLast().velocity().magnitude(), 1e-6);
  }

  @Test
  public void aSidewaysVelocityBiasAboveTheArrivalSpeedNeverArrives() {
    Vector3D target = new Vector3D(10, 0, 10);
    // an arrival distance of 1 m, so only the speed reading keeps it from arriving
    WaypointController waypoint = new WaypointController(target, 1, 0.5, ControlGains.DEFAULT,
        new NavigationSensors(Sensors.POSITION,
            new BiasedSensor(Sensors.VELOCITY, new Vector3D(0, 0.6, 0))));
    TestDrone drone = new TestDrone(POINT);

    boolean everArrived = false;
    for (int step = 0; step < 3000; step++) {
      everArrived |= waypoint.hasArrived(drone);
      ClosedLoop.fly(waypoint, drone, NoWind.INSTANCE, ClosedLoop.DT);
    }

    assertFalse(everArrived, "0.6 m away, inside 1 m, but it reads 0.6 m/s standing still");
    assertEquals(0.6, target.subtract(drone.getPosition()).magnitude(), 1e-4);
  }

  @Test
  public void aVelocityBiasAgainstItsTravelPassesTheArrivalCheckOnlyWhileOvershooting() {
    Vector3D target = new Vector3D(10, 0, 10);
    WaypointController waypoint = new WaypointController(target, 0.5, 0.5, ControlGains.DEFAULT,
        new NavigationSensors(Sensors.POSITION,
            new BiasedSensor(Sensors.VELOCITY, new Vector3D(-0.6, 0, 0))));
    TestDrone drone = new TestDrone(POINT);

    double firstArrivalSpeed = -1;
    boolean arrivedAtTheEnd = false;
    for (int step = 0; step < 3000; step++) {
      arrivedAtTheEnd = waypoint.hasArrived(drone);
      if (arrivedAtTheEnd && firstArrivalSpeed < 0) {
        firstArrivalSpeed = drone.getVelocity().magnitude();
      }
      ClosedLoop.fly(waypoint, drone, NoWind.INSTANCE, ClosedLoop.DT);
    }

    assertTrue(firstArrivalSpeed > 0.5, "really faster than the limit: " + firstArrivalSpeed);
    assertFalse(arrivedAtTheEnd, "settled 0.6 m past the point it no longer counts");
    assertEquals(10.6, drone.getPosition().x(), 1e-4);
  }

  @Test
  public void withNoisySensorsAWaypointStillArrives() {
    Vector3D target = new Vector3D(10, 0, 10);
    WaypointController waypoint =
        new WaypointController(target, 0.5, 0.5, ControlGains.DEFAULT, noisy(0.05, 3));
    TestDrone drone = new TestDrone(POINT);

    double arrivedAt = -1;
    for (int step = 1; step <= 2000 && arrivedAt < 0; step++) {
      ClosedLoop.fly(waypoint, drone, NoWind.INSTANCE, ClosedLoop.DT);
      if (waypoint.hasArrived(drone)) {
        arrivedAt = step * ClosedLoop.DT;
      }
    }

    // no wind; measured 3.22 s, the same as with exact sensors
    assertTrue(arrivedAt > 0 && arrivedAt < 5, "arrived at " + arrivedAt + " s");
    assertTrue(target.subtract(drone.getPosition()).magnitude() < 0.5);
  }
}
