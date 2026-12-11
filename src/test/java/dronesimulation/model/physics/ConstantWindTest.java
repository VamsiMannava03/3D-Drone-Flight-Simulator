package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ConstantWind}.
 */
public class ConstantWindTest {

  private static final double EPS = 1e-12;

  @Test
  public void isTheSameEverywhere() {
    ConstantWind wind = new ConstantWind(new Vector3D(3, -1, 0));

    assertEquals(new Vector3D(3, -1, 0), wind.airVelocityAt(Vector3D.ZERO));
    assertEquals(new Vector3D(3, -1, 0), wind.airVelocityAt(new Vector3D(100, -50, 300)));
  }

  @Test
  public void aWestWindBlowsTowardTheEast() {
    Vector3D air = ConstantWind.from(Compass.WEST, 5).velocity();

    assertEquals(5, air.x(), EPS);
    assertEquals(0, air.y(), EPS);
    assertEquals(0, air.z(), EPS);
  }

  @Test
  public void namedWindsHaveNoNegativeZeros() {
    // scale(-5) of (-1, 0, 0) gives (5, -0.0, -0.0), which a record does not equal (5, 0, 0)
    assertEquals(new Vector3D(5, 0, 0), ConstantWind.from(Compass.WEST, 5).velocity());
    assertEquals(new Vector3D(0, -5, 0), ConstantWind.from(Compass.NORTH, 5).velocity());
  }

  @Test
  public void aNorthWindBlowsTowardTheSouth() {
    Vector3D air = ConstantWind.from(Compass.NORTH, 5).velocity();

    assertEquals(0, air.x(), EPS);
    assertEquals(-5, air.y(), EPS);
  }

  @Test
  public void aDiagonalWindHasTheGivenSpeed() {
    Vector3D air = ConstantWind.from(Compass.SOUTH_WEST, 5).velocity();

    assertEquals(5, air.magnitude(), EPS);
    assertEquals(air.x(), air.y(), EPS);
  }

  @Test
  public void aBodyLeftInTheWindDriftsTowardWindSpeed() {
    double mass = 0.5;
    double k = 0.1;
    ConstantWind wind = ConstantWind.from(Compass.WEST, 5);
    PointMass balloon = new PointMass(mass, new Vector3D(0, 0, 50));
    OwnPhysicsEngine engine = new OwnPhysicsEngine(List.of(new QuadraticDrag(k, wind)));
    engine.addBody(balloon);

    for (int i = 0; i < 3000; i++) {
      engine.step(PhysicsConstants.TIME_STEP);
    }

    // Speed relative to the air u solves du/dt = -(k/m) u^2, so u(t) = 1 / (1/u0 + k t / m)
    double t = 30;
    double expected = 5 - 1 / (1.0 / 5 + k * t / mass);
    assertEquals(expected, balloon.getVelocity().x(), 0.01);
    assertTrue(balloon.getVelocity().x() < 5, "never faster than the wind");
  }

  @Test
  public void rejectsInvalidInput() {
    assertThrows(NullPointerException.class, () -> new ConstantWind(null));
    assertThrows(NullPointerException.class, () -> ConstantWind.from(null, 5));
    assertThrows(IllegalArgumentException.class, () -> ConstantWind.from(Compass.WEST, -1));
    assertThrows(IllegalArgumentException.class,
        () -> ConstantWind.from(Compass.WEST, Double.NaN));
  }

  @Test
  public void calmAirFromAnyDirectionIsAllowed() {
    assertEquals(Vector3D.ZERO, ConstantWind.from(Compass.NORTH, 0).velocity());
  }
}
