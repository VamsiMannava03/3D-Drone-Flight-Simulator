package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ClosedLoop.Sample;
import dronesimulation.model.drones.sensors.BiasedSensor;
import dronesimulation.model.drones.sensors.Sensors;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link AltitudeHoldController}, flown on the real physics engine.
 */
public class AltitudeHoldControllerTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final ConstantWind EAST_WIND = new ConstantWind(new Vector3D(5, 0, 0));
  private static final double HOVER_THROTTLE =
      TestDrone.MASS * PhysicsConstants.GRAVITY / TestDrone.MAX_THRUST;

  @Test
  public void climbsToItsAltitudeAndStaysThere() {
    AltitudeHoldController hold = new AltitudeHoldController(10);

    List<Sample> flight =
        ClosedLoop.fly(hold, new TestDrone(new Vector3D(0, 0, 1)), EAST_WIND, 15);

    for (Sample sample : flight) {
      double z = sample.position().z();
      assertTrue(z < 10.001, "overshoot at " + sample.time() + " s: z = " + z);
      if (sample.time() >= 8) {
        assertEquals(10, z, 0.10, "at " + sample.time() + " s");
      }
      assertTrue(Math.abs(sample.velocity().z()) < 2.2, "vertical speed limit");
    }
  }

  @Test
  public void alwaysPushesStraightUpSoTheWindCarriesItAway() {
    // Altitude hold only: holding a position is the hover controller's job
    AltitudeHoldController hold = new AltitudeHoldController(10);

    List<Sample> flight =
        ClosedLoop.fly(hold, new TestDrone(new Vector3D(0, 0, 10)), EAST_WIND, 15);

    for (Sample sample : flight) {
      assertEquals(Vector3D.UP, sample.command().direction());
    }
    assertEquals(10, flight.getLast().position().z(), 0.01, "still at its altitude");
    assertTrue(flight.getLast().position().x() > 10, "drifted downwind");
  }

  @Test
  public void ignoresWhereTheDroneIsSideways() {
    AltitudeHoldController hold = new AltitudeHoldController(10);
    TestDrone drone = new TestDrone(new Vector3D(50, -20, 10), new Vector3D(3, 0, 0));

    ControlCommand command = hold.decide(drone, DT);

    assertEquals(HOVER_THROTTLE, command.throttle(), 1e-12);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void resetForgetsTheIntegral() {
    AltitudeHoldController hold = new AltitudeHoldController(10);
    TestDrone sinking = new TestDrone(new Vector3D(0, 0, 10), new Vector3D(0, 0, -0.1));
    for (int i = 0; i < 10; i++) {
      hold.decide(sinking, DT);
    }
    TestDrone still = new TestDrone(new Vector3D(0, 0, 10));

    hold.reset();

    assertEquals(HOVER_THROTTLE, hold.decide(still, DT).throttle(), 1e-12);
  }

  @Test
  public void neverArrivesAndKeepsItsAltitudeAndGains() {
    ControlGains gains = new ControlGains(2, 4, 0.5, 3, 1, Math.toRadians(20));
    AltitudeHoldController hold = new AltitudeHoldController(25.5, gains);

    assertFalse(hold.hasArrived(new TestDrone(new Vector3D(0, 0, 25.5))));
    assertEquals(25.5, hold.getAltitude(), 0);
    assertEquals(Optional.empty(), hold.target(), "a height, not a point");
    assertSame(gains, hold.getGains());
    assertSame(ControlGains.DEFAULT, new AltitudeHoldController(1).getGains());
  }

  @Test
  public void rejectsAnAltitudeThatIsNotFiniteAndInvalidArguments() {
    AltitudeHoldController hold = new AltitudeHoldController(10);

    assertThrows(IllegalArgumentException.class, () -> new AltitudeHoldController(Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> new AltitudeHoldController(Double.POSITIVE_INFINITY));
    assertThrows(NullPointerException.class, () -> new AltitudeHoldController(10, null));
    assertThrows(NullPointerException.class, () -> hold.decide(null, DT));
    assertThrows(IllegalArgumentException.class,
        () -> hold.decide(new TestDrone(Vector3D.UP), Double.NaN));
  }

  @Test
  public void itReadsTheHeightThroughItsSensors() {
    assertSame(NavigationSensors.EXACT, new AltitudeHoldController(10).getSensors());
    NavigationSensors altimeter = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(3, 4, 0.5)), Sensors.VELOCITY);
    AltitudeHoldController biased =
        new AltitudeHoldController(10, ControlGains.DEFAULT, altimeter);
    assertSame(altimeter, biased.getSensors());

    // reading 0.5 m high (and sideways, which it ignores) gives the command for 10.5 m
    assertEquals(
        new AltitudeHoldController(10).decide(new TestDrone(new Vector3D(0, 0, 10.5)), DT),
        biased.decide(new TestDrone(new Vector3D(0, 0, 10)), DT));
    assertThrows(NullPointerException.class,
        () -> new AltitudeHoldController(10, ControlGains.DEFAULT, null));
    assertThrows(IllegalArgumentException.class,
        () -> new AltitudeHoldController(Double.NaN, ControlGains.DEFAULT, altimeter));
  }
}
