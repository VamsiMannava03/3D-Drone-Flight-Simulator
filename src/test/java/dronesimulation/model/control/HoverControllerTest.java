package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ClosedLoop.Sample;
import dronesimulation.model.drones.sensors.BiasedSensor;
import dronesimulation.model.drones.sensors.Sensors;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.NoWind;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link HoverController}, flown on the real physics engine.
 */
public class HoverControllerTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final Vector3D POINT = new Vector3D(0, 0, 10);
  private static final ConstantWind EAST_WIND = new ConstantWind(new Vector3D(5, 0, 0));

  @Test
  public void holdsItsPointInAStrongWind() {
    HoverController hover = new HoverController(POINT);

    List<Sample> flight = ClosedLoop.fly(hover, new TestDrone(POINT), EAST_WIND, 30);

    // The wind pushes it off a little at first; the integral then cancels the drag completely
    double worst = flight.stream().mapToDouble(s -> s.distanceTo(POINT)).max().orElseThrow();
    assertTrue(worst < 0.06, "worst drift " + worst);
    assertTrue(flight.getLast().distanceTo(POINT) < 0.01);
  }

  @Test
  public void returnsToItsPointFromThreeMetresAway() {
    HoverController hover = new HoverController(POINT);

    // (2, 0, 8) is 2.83 m from the point
    List<Sample> flight =
        ClosedLoop.fly(hover, new TestDrone(new Vector3D(2, 0, 8)), NoWind.INSTANCE, 20);

    assertTrue(ClosedLoop.settleTime(flight, POINT, 0.10) <= 3.0);
    assertTrue(flight.getLast().distanceTo(POINT) < 0.01);
  }

  @Test
  public void theSameFlightTwiceGivesTheSameResult() {
    // FR19: no randomness and no wall-clock time
    List<Sample> first =
        ClosedLoop.fly(new HoverController(POINT), new TestDrone(Vector3D.UP), EAST_WIND, 5);
    List<Sample> second =
        ClosedLoop.fly(new HoverController(POINT), new TestDrone(Vector3D.UP), EAST_WIND, 5);

    assertEquals(first, second);
  }

  @Test
  public void neverArrives() {
    HoverController hover = new HoverController(POINT);

    assertFalse(hover.hasArrived(new TestDrone(POINT)));
  }

  @Test
  public void resetForgetsTheWindItLearned() {
    HoverController hover = new HoverController(POINT);
    ClosedLoop.fly(hover, new TestDrone(POINT), EAST_WIND, 10);
    TestDrone still = new TestDrone(POINT);
    double hoverThrottle = TestDrone.MASS * PhysicsConstants.GRAVITY / TestDrone.MAX_THRUST;
    assertNotEquals(Vector3D.UP, hover.decide(still, DT).direction());

    hover.reset();

    ControlCommand command = hover.decide(still, DT);
    assertEquals(hoverThrottle, command.throttle(), 1e-12);
    assertEquals(Vector3D.UP, command.direction());
  }

  @Test
  public void keepsItsPointAndGains() {
    ControlGains gains = new ControlGains(2, 4, 0.5, 3, 1, Math.toRadians(20));
    HoverController hover = new HoverController(POINT, gains);

    assertEquals(POINT, hover.getTarget());
    assertEquals(Optional.of(POINT), hover.target());
    assertSame(gains, hover.getGains());
    assertSame(ControlGains.DEFAULT, new HoverController(POINT).getGains());
  }

  @Test
  public void rejectsMissingArgumentsAndAnInvalidStep() {
    HoverController hover = new HoverController(POINT);

    assertThrows(NullPointerException.class, () -> new HoverController(null));
    assertThrows(NullPointerException.class, () -> new HoverController(POINT, null));
    assertThrows(NullPointerException.class, () -> hover.decide(null, DT));
    assertThrows(IllegalArgumentException.class, () -> hover.decide(new TestDrone(POINT), 0));
  }

  @Test
  public void itReadsTheDroneThroughItsSensors() {
    assertSame(NavigationSensors.EXACT, new HoverController(POINT).getSensors());
    NavigationSensors gps = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(1, 0, 0)), Sensors.VELOCITY);
    HoverController biased = new HoverController(POINT, ControlGains.DEFAULT, gps);
    assertSame(gps, biased.getSensors());
    assertSame(ControlGains.DEFAULT, biased.getGains());

    // a GPS reading 1 m east gives the command for a drone really 1 m east
    assertEquals(new HoverController(POINT).decide(new TestDrone(new Vector3D(1, 0, 10)), DT),
        biased.decide(new TestDrone(POINT), DT));
    assertThrows(NullPointerException.class,
        () -> new HoverController(POINT, ControlGains.DEFAULT, null));
  }
}
