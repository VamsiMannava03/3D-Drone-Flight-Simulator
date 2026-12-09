package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.NullDrone;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NullFlightController} and the default methods of {@link FlightController}.
 */
public class NullFlightControllerTest {

  private final FlightController controller = NullFlightController.INSTANCE;
  private final Drone drone = NullDrone.INSTANCE;

  @Test
  public void alwaysReturnsTheIdleCommand() {
    assertSame(ControlCommand.IDLE, controller.decide(drone, PhysicsConstants.TIME_STEP));
    assertSame(ControlCommand.IDLE, controller.decide(drone, 1.0));
  }

  @Test
  public void neverArrives() {
    assertFalse(controller.hasArrived(drone));
  }

  @Test
  public void resetDoesNothing() {
    assertDoesNotThrow(controller::reset);
    assertSame(ControlCommand.IDLE, controller.decide(drone, PhysicsConstants.TIME_STEP));
  }

  @Test
  public void rejectsANullDrone() {
    assertThrows(NullPointerException.class,
        () -> controller.decide(null, PhysicsConstants.TIME_STEP));
  }

  @Test
  public void rejectsATimeStepThatIsNotPositiveAndFinite() {
    assertThrows(IllegalArgumentException.class, () -> controller.decide(drone, 0));
    assertThrows(IllegalArgumentException.class, () -> controller.decide(drone, -0.01));
    assertThrows(IllegalArgumentException.class, () -> controller.decide(drone, Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> controller.decide(drone, Double.POSITIVE_INFINITY));
  }

  @Test
  public void hasNoTarget() {
    assertEquals(Optional.empty(), controller.target());
  }

  @Test
  public void aLambdaControllerGetsTheDefaults() {
    FlightController full = (d, dt) -> new ControlCommand(1, Vector3D.UP);

    assertEquals(1, full.decide(drone, PhysicsConstants.TIME_STEP).throttle(), 0);
    assertFalse(full.hasArrived(drone));
    assertDoesNotThrow(full::reset);
    assertEquals(Optional.empty(), full.target());
  }
}
