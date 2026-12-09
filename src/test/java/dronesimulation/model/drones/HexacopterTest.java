package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.DragArea;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Hexacopter}. Shared behavior is tested in {@link QuadcopterTest}.
 */
public class HexacopterTest {

  private static final DragArea DRAG = new DragArea(0.03, 0.08);

  @Test
  public void keepsItsSpecificationsAndStartsIdle() {
    Battery battery = new Battery(80, 600);
    Hexacopter drone = new Hexacopter("h1", 2.5, 60, 0.45, DRAG, battery, Vector3D.ZERO);
    assertEquals("h1", drone.getId());
    assertEquals(2.5, drone.getMass(), 0);
    assertEquals(60, drone.getMaxThrust(), 0);
    assertEquals(0.45, drone.getRadius(), 0);
    assertSame(DRAG, drone.getDragArea());
    assertSame(IdleState.INSTANCE, drone.getState());
  }

  @Test
  public void thrustScalesWithThrottle() {
    Hexacopter drone =
        new Hexacopter("h1", 2.5, 60, 0.45, DRAG, new Battery(80, 600), Vector3D.ZERO);
    drone.setThrottle(0.5);
    assertEquals(new Vector3D(0, 0, 30), drone.ownForces());
  }

  @Test
  public void rejectsInvalidSpecifications() {
    assertThrows(IllegalArgumentException.class,
        () -> new Hexacopter("h1", 0, 60, 0.45, DRAG, new Battery(1, 1), Vector3D.ZERO));
  }
}
