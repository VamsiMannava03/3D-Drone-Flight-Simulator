package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dronesimulation.model.Vector3D;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Compass}.
 */
public class CompassTest {

  private static final double EPS = 1e-12;

  @Test
  public void mainDirectionsPointAlongTheAxes() {
    assertEquals(new Vector3D(0, 1, 0), Compass.NORTH.toward());
    assertEquals(new Vector3D(1, 0, 0), Compass.EAST.toward());
    assertEquals(new Vector3D(0, -1, 0), Compass.SOUTH.toward());
    assertEquals(new Vector3D(-1, 0, 0), Compass.WEST.toward());
  }

  @Test
  public void everyDirectionIsAHorizontalUnitVector() {
    for (Compass direction : Compass.values()) {
      assertEquals(1, direction.toward().magnitude(), EPS, direction.name());
      assertEquals(0, direction.toward().z(), 0, direction.name());
    }
  }

  @Test
  public void diagonalsSitHalfwayBetweenTheirNeighbours() {
    Vector3D northEast = Compass.NORTH.toward().add(Compass.EAST.toward()).normalize();

    assertEquals(northEast.x(), Compass.NORTH_EAST.toward().x(), EPS);
    assertEquals(northEast.y(), Compass.NORTH_EAST.toward().y(), EPS);
  }

  @Test
  public void oppositeDirectionsCancel() {
    assertEquals(0, Compass.NORTH_WEST.toward().add(Compass.SOUTH_EAST.toward()).magnitude(), EPS);
    assertEquals(0, Compass.NORTH_EAST.toward().add(Compass.SOUTH_WEST.toward()).magnitude(), EPS);
  }
}
