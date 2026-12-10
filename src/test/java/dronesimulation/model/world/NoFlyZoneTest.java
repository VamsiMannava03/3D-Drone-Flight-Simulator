package dronesimulation.model.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NoFlyZone}.
 */
class NoFlyZoneTest {

  // Centre (0, 0), radius 50, ceiling 120
  private final NoFlyZone hospital = new NoFlyZone("hospital", 0, 0, 50, 120);

  @Test
  void keepsItsValues() {
    NoFlyZone zone = new NoFlyZone("airport", 10, -20, 30, 40);

    assertEquals("airport", zone.id());
    assertEquals(10, zone.centreX(), 0);
    assertEquals(-20, zone.centreY(), 0);
    assertEquals(30, zone.radius(), 0);
    assertEquals(40, zone.ceiling(), 0);
  }

  @Test
  void containsItsCentre() {
    assertTrue(hospital.contains(new Vector3D(0, 0, 10)));
  }

  @Test
  void containsPointsOnTheEdge() {
    assertTrue(hospital.contains(new Vector3D(30, 40, 100)));
    assertTrue(hospital.contains(new Vector3D(0, 0, 120)));
  }

  @Test
  void doesNotContainPointsJustOutside() {
    assertFalse(hospital.contains(new Vector3D(50.01, 0, 10)));
    assertFalse(hospital.contains(new Vector3D(0, 0, 120.01)));
  }

  @Test
  void isACylinderNotASphere() {
    // Far out to the side at ground level, but still inside the circle
    assertTrue(hospital.contains(new Vector3D(0, 49, 0)));
    // High up over the centre, but below the ceiling
    assertTrue(hospital.contains(new Vector3D(0, 0, 119)));
  }

  @Test
  void isACircleNotASquare() {
    // 40 m along each axis is inside a 50 m square but 56.6 m from the centre
    assertFalse(hospital.contains(new Vector3D(40, 40, 10)));
    assertFalse(hospital.contains(new Vector3D(-40, -40, 10)));
  }

  @Test
  void worksWithAnOffCentreZone() {
    NoFlyZone zone = new NoFlyZone("park", 100, 100, 10, 20);

    assertTrue(zone.contains(new Vector3D(105, 100, 5)));
    assertFalse(zone.contains(new Vector3D(0, 0, 5)));
  }

  @Test
  void rejectsABadId() {
    assertThrows(NullPointerException.class, () -> new NoFlyZone(null, 0, 0, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone(" ", 0, 0, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone("a\nb", 0, 0, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone("a\rb", 0, 0, 1, 1));
  }

  @Test
  void rejectsACentreThatIsNotFinite() {
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone("z", Double.NaN, 0, 1, 1));
    assertThrows(IllegalArgumentException.class,
        () -> new NoFlyZone("z", 0, Double.POSITIVE_INFINITY, 1, 1));
  }

  @Test
  void rejectsARadiusThatIsNotPositive() {
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone("z", 0, 0, 0, 1));
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone("z", 0, 0, -5, 1));
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone("z", 0, 0, Double.NaN, 1));
  }

  @Test
  void rejectsACeilingThatIsNotPositive() {
    assertThrows(IllegalArgumentException.class, () -> new NoFlyZone("z", 0, 0, 1, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new NoFlyZone("z", 0, 0, 1, Double.POSITIVE_INFINITY));
  }

  @Test
  void rejectsANullPoint() {
    assertThrows(NullPointerException.class, () -> hospital.contains(null));
  }
}
