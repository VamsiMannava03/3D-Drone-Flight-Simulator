package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.events.NullEventPublisher;
import org.junit.jupiter.api.Test;

/**
 * Tests the default methods of {@link Drone}, using {@link TestDrone}, which overrides none of
 * them.
 */
public class DroneDefaultsTest {

  private final Drone drone = new TestDrone(Vector3D.ZERO);

  @Test
  public void carriesNoPayloadAndCannotTakeOne() {
    assertTrue(drone.getPayload().isEmpty());
    assertThrows(UnsupportedOperationException.class, () -> drone.attachPayload(new Payload(1)));
    assertThrows(UnsupportedOperationException.class, drone::releasePayload);
  }

  @Test
  public void acceptsAnyPublisherButNull() {
    drone.setEvents(NullEventPublisher.INSTANCE);
    assertThrows(NullPointerException.class, () -> drone.setEvents(null));
  }

  @Test
  public void isNeitherLandedNorCrashed() {
    assertFalse(drone.isTakingOff());
    assertFalse(drone.isLanded());
    assertFalse(drone.isCrashed());
  }

  @Test
  public void isNotFlyingByDefault() {
    assertFalse(drone.isFlying());
  }

  @Test
  public void itsThrustIsItsOwnForcesByDefault() {
    assertEquals(drone.ownForces(), drone.getThrust());
  }
}
