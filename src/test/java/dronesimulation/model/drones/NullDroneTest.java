package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NullDrone}.
 */
public class NullDroneTest {

  private final Drone drone = NullDrone.INSTANCE;

  @Test
  public void reportsEmptyValues() {
    assertEquals("none", drone.getId());
    assertEquals(0, drone.getBatteryLevel(), 0);
    assertEquals(0, drone.getMaxThrust(), 0);
    assertEquals(0, drone.getBatteryCapacity(), 0);
    assertEquals(0, drone.getRadius(), 0);
    assertEquals(0, drone.getThrottle(), 0);
    assertEquals(Vector3D.UP, drone.getThrustDirection());
    assertEquals(Vector3D.ZERO, drone.getPosition());
    assertEquals(Vector3D.ZERO, drone.getVelocity());
    assertEquals(Vector3D.ZERO, drone.ownForces());
  }

  @Test
  public void hasPositiveMassAndIsNeverActive() {
    assertTrue(drone.getMass() > 0);
    assertFalse(drone.isActive());
    assertFalse(drone.isLanded());
    assertFalse(drone.isCrashed());
  }

  @Test
  public void usesTheNullState() {
    assertSame(NullDroneState.INSTANCE, drone.getState());
  }

  @Test
  public void ignoresSettersUpdatesAndLifecycleActions() {
    drone.setThrottle(0.5);
    drone.setThrustDirection(new Vector3D(1, 0, 0));
    drone.setPosition(new Vector3D(1, 2, 3));
    drone.setVelocity(new Vector3D(4, 5, 6));
    drone.update(0.01);
    drone.onGroundContact(5);
    drone.takeOff();
    drone.climbComplete();
    drone.land();
    drone.crash();
    drone.attachPayload(new Payload(1));
    drone.releasePayload();
    assertEquals(0, drone.getThrottle(), 0);
    assertEquals(Vector3D.UP, drone.getThrustDirection());
    assertEquals(Vector3D.ZERO, drone.getPosition());
    assertEquals(Vector3D.ZERO, drone.getVelocity());
    assertSame(NullDroneState.INSTANCE, drone.getState());
    assertTrue(drone.getPayload().isEmpty());
  }

  @Test
  public void ignoresANullPublisher() {
    NullDrone.INSTANCE.setEvents(null);
    assertFalse(NullDrone.INSTANCE.isActive());
  }
}
