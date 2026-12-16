package dronesimulation.model.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Tests for {@link ZoneDetour}. */
public class ZoneDetourTest {

  private static final NoFlyZone HOSPITAL = new NoFlyZone("hospital", 20, 46, 12, 30);
  private static final List<NoFlyZone> ZONES = List.of(HOSPITAL);

  /** Every straight line of the way, from the start, stays clear of the zone. */
  private static void assertClear(Vector3D from, List<Vector3D> way, NoFlyZone zone) {
    List<Vector3D> all = new ArrayList<>(List.of(from));
    all.addAll(way);
    for (int i = 0; i + 1 < all.size(); i++) {
      double distance = ZoneDetour.distanceToLine(zone.centreX(), zone.centreY(), all.get(i),
          all.get(i + 1));
      assertTrue(distance >= zone.radius() + ZoneDetour.MARGIN / 2 - 1e-9,
          "leg " + i + " passes " + distance + " m from the centre");
    }
  }

  @Test
  public void aClearLineGoesStraight() {
    Vector3D to = new Vector3D(50, 0, 15);
    assertEquals(List.of(to), ZoneDetour.route(new Vector3D(-10, 0, 15), to, ZONES));
  }

  @Test
  public void aLineThroughTheZoneGoesRoundItAndEndsAtTheGoal() {
    Vector3D from = new Vector3D(-10, 46, 15);
    Vector3D to = new Vector3D(50, 46, 15);
    List<Vector3D> way = ZoneDetour.route(from, to, ZONES);
    assertTrue(way.size() > 2, way.toString());
    assertEquals(to, way.get(way.size() - 1));
    assertClear(from, way, HOSPITAL);
    for (Vector3D point : way) {
      assertEquals(15, point.z(), 1e-12, "it keeps the goal's height");
    }
  }

  @Test
  public void itTakesTheShorterSide() {
    // the straight line passes just north of the centre, so the way round the north is shorter
    Vector3D from = new Vector3D(-10, 48, 15);
    Vector3D to = new Vector3D(50, 48, 15);
    List<Vector3D> way = ZoneDetour.route(from, to, ZONES);
    for (Vector3D point : way.subList(0, way.size() - 1)) {
      assertTrue(point.y() > HOSPITAL.centreY(), "round the north: " + point);
    }
    List<Vector3D> south = ZoneDetour.route(new Vector3D(-10, 44, 15),
        new Vector3D(50, 44, 15), ZONES);
    for (Vector3D point : south.subList(0, south.size() - 1)) {
      assertTrue(point.y() < HOSPITAL.centreY(), "round the south: " + point);
    }
  }

  @Test
  public void aWayAcrossTheMiddleIsTheSameEveryTime() {
    Vector3D from = new Vector3D(-10, 46, 15);
    Vector3D to = new Vector3D(50, 46, 15);
    assertEquals(ZoneDetour.route(from, to, ZONES), ZoneDetour.route(from, to, ZONES));
  }

  @Test
  public void aDroneAboveTheCeilingFliesStraightOver() {
    Vector3D to = new Vector3D(50, 46, 40);
    assertEquals(List.of(to), ZoneDetour.route(new Vector3D(-10, 46, 40), to, ZONES));
    assertTrue(ZoneDetour.crosses(new Vector3D(-10, 46, 40), new Vector3D(50, 46, 10), HOSPITAL),
        "coming down low on the way, it goes round");
  }

  @Test
  public void aDroneAlreadyInsideFliesStraightOut() {
    Vector3D to = new Vector3D(60, 46, 15);
    assertEquals(List.of(to), ZoneDetour.route(new Vector3D(20, 46, 15), to, ZONES));
  }

  @Test
  public void aGoalJustOutsideTheEdgeIsReachedWithoutGoingRoundAgain() {
    Vector3D from = new Vector3D(-10, 46, 15);
    Vector3D to = new Vector3D(20 + 13.5, 46, 15); // inside the margin, outside the zone
    List<Vector3D> way = ZoneDetour.route(from, to, ZONES);
    assertEquals(to, way.get(way.size() - 1));
    assertTrue(way.size() < 12, "one way round: " + way.size() + " points");
    for (Vector3D point : way) {
      assertFalse(HOSPITAL.contains(point), point.toString());
    }
  }

  @Test
  public void aLineThatOnlyGrazesTheMarginFromNearTheEdgeIsLeftAlone() {
    Vector3D from = new Vector3D(20, 46 + 13, 15); // 1 m outside the edge, heading away
    assertFalse(ZoneDetour.crosses(from, new Vector3D(20, 90, 15), HOSPITAL));
  }

  @Test
  public void itGoesRoundTwoZonesInTurn() {
    NoFlyZone west = new NoFlyZone("west", 0, 0, 8, 30);
    NoFlyZone east = new NoFlyZone("east", 40, 0, 8, 30);
    Vector3D from = new Vector3D(-30, 0, 10);
    List<Vector3D> way = ZoneDetour.route(from, new Vector3D(70, 0, 10), List.of(west, east));
    assertClear(from, way, west);
    assertClear(from, way, east);
  }

  @Test
  public void findsTheZoneAPointIsIn() {
    assertEquals(Optional.of(HOSPITAL), ZoneDetour.zoneAt(new Vector3D(20, 46, 10), ZONES));
    assertEquals(Optional.empty(), ZoneDetour.zoneAt(new Vector3D(20, 46, 31), ZONES));
    assertEquals(Optional.of(HOSPITAL), ZoneDetour.firstCrossed(new Vector3D(-10, 46, 15),
        new Vector3D(50, 46, 15), ZONES));
  }

  @Test
  public void measuresTheDistanceToALine() {
    Vector3D a = new Vector3D(0, 0, 0);
    Vector3D b = new Vector3D(10, 0, 0);
    assertEquals(3, ZoneDetour.distanceToLine(5, 3, a, b), 1e-12);
    assertEquals(5, ZoneDetour.distanceToLine(-3, 4, a, b), 1e-12, "past the start");
    assertEquals(5, ZoneDetour.distanceToLine(3, 4, a, a), 1e-12, "a line of no length");
  }

  @Test
  public void rejectsMissingArguments() {
    Vector3D p = Vector3D.ZERO;
    assertThrows(NullPointerException.class, () -> ZoneDetour.route(null, p, ZONES));
    assertThrows(NullPointerException.class, () -> ZoneDetour.route(p, null, ZONES));
    assertThrows(NullPointerException.class, () -> ZoneDetour.route(p, p, null));
    assertThrows(NullPointerException.class, () -> ZoneDetour.zoneAt(null, ZONES));
  }
}
