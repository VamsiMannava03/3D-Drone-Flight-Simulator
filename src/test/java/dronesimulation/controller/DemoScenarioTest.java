package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for {@link DemoScenario}. */
public class DemoScenarioTest {

  private static SimulationEngine demo(long seed) {
    return new SimulationEngine(DemoScenario.factory(seed));
  }

  @Test
  public void startsWithFourQuadcoptersAndAPlaneOnTheirPadsAndATown() {
    WorldSnapshot start = demo(DemoScenario.DEFAULT_SEED).snapshot();

    assertEquals(5, start.drones().size());
    for (DroneSnapshot d : start.drones().subList(0, 4)) {
      assertEquals(0, d.position().z());
      assertEquals(d.position(), d.home());
      assertEquals("FLYING", d.state());
    }
    DroneSnapshot plane = start.drones().get(4);
    assertEquals("p1", plane.id());
    assertEquals("FixedWing", plane.type());
    assertEquals("IDLE", plane.state());
    assertEquals(new Vector3D(-40, -60, 0), plane.position());
    assertEquals(plane.position(), plane.home());
    assertEquals(17, DemoScenario.town().size());
    assertTrue(start.obstacles().stream().allMatch(o -> o instanceof Building));
  }

  @Test
  public void theDronesTakeOffAndFlyTowardsTheirTargets() {
    SimulationEngine engine = demo(DemoScenario.DEFAULT_SEED);

    for (int i = 0; i < 1000; i++) {
      engine.step();
    }

    for (DroneSnapshot d : engine.snapshot().drones().subList(0, 4)) {
      assertEquals("FLYING", d.state(), d.id() + " is still flying");
      assertTrue(d.position().z() > 5, d.id() + " climbed: " + d.position());
    }
    DroneSnapshot plane = engine.snapshot().drones().get(4);
    assertEquals("TAKING_OFF", plane.state(), "the plane is still climbing to 30 m");
    assertTrue(plane.position().z() > 20, "the plane climbed: " + plane.position());
    DroneSnapshot q1 = engine.snapshot().drones().get(0);
    assertNotNull(q1.target());
    assertTrue(q1.position().subtract(new Vector3D(10, 5, 15)).magnitude() < 3,
        "q1 holds near its hover point: " + q1.position());
  }

  @Test
  public void theSameSeedGivesTheSameFlightAndAnotherSeedDoesNot() {
    SimulationEngine a = demo(7);
    SimulationEngine b = demo(7);
    SimulationEngine c = demo(8);

    for (int i = 0; i < 300; i++) {
      a.step();
      b.step();
      c.step();
    }

    assertEquals(a.snapshot().drones(), b.snapshot().drones());
    assertNotEquals(a.snapshot().drones(), c.snapshot().drones());
  }

  @Test
  public void theDefaultWindIsTheSameAsNoWindGiven() {
    SimulationEngine plain = new SimulationEngine(DemoScenario.factory(42));
    SimulationEngine windy =
        new SimulationEngine(DemoScenario.factory(42, DemoScenario.DEFAULT_WIND));
    plain.seek(5);
    windy.seek(5);

    assertEquals(plain.snapshot(), windy.snapshot());
  }

  @Test
  public void strongerWindChangesTheFlight() {
    SimulationEngine calm = new SimulationEngine(DemoScenario.factory(42, 0));
    SimulationEngine stormy = new SimulationEngine(DemoScenario.factory(42, 10));
    calm.seek(5);
    stormy.seek(5);

    assertNotEquals(calm.snapshot().drones(), stormy.snapshot().drones());
  }

  @Test
  public void rejectsAWindOutOfRange() {
    assertThrows(IllegalArgumentException.class, () -> DemoScenario.factory(1, -1));
    assertThrows(IllegalArgumentException.class,
        () -> DemoScenario.factory(1, DemoScenario.MAX_WIND + 1));
    assertThrows(IllegalArgumentException.class, () -> DemoScenario.factory(1, Double.NaN));
  }

  @Test
  public void thePlaneFliesItsMissionAndLandsOnTheFlatGround() {
    for (double wind : new double[] {0, DemoScenario.DEFAULT_WIND.speed(), 5, 8}) {
      SimulationEngine engine = new SimulationEngine(DemoScenario.factory(42, wind));
      DroneSnapshot plane = engine.snapshot().drones().get(4);
      for (int step = 0; step < 15_000 && !plane.state().equals("LANDED"); step++) { // 150 s
        engine.step();
        plane = engine.snapshot().drones().get(4);
        assertNotEquals("CRASHED", plane.state(), wind + " m/s: crashed at " + plane.position());
      }
      engine.step(); // the mission finishes on the step after it lands

      assertEquals("LANDED", plane.state(), wind + " m/s: " + plane.position());
      assertTrue(engine.getEvents().stream().anyMatch(e -> e.droneId().equals("p1")
          && e.kind() == FlightEvent.Kind.MISSION_COMPLETE), wind + " m/s: " + engine.getEvents());
      // the land is flat 420 m around the town (Landscape.FLAT_RADIUS); the hills start there
      double out = Math.hypot(plane.position().x(), plane.position().y());
      assertTrue(out < 420, wind + " m/s: landed " + out + " m out");
    }
  }

  @Test
  public void inCalmAirThePlaneIsLaunchedWestAwayFromTheTown() {
    SimulationEngine engine = new SimulationEngine(DemoScenario.factory(42, Wind.CALM));
    engine.step();

    Vector3D velocity = engine.snapshot().drones().get(4).velocity();
    assertEquals(-15, velocity.x(), 0.5, "launched west: " + velocity);
    assertEquals(0, velocity.y(), 1e-9);
  }

  @Test
  public void noDroneEverFliesIntoABuilding() {
    for (long seed : new long[] {DemoScenario.DEFAULT_SEED, 1, 2, 3, 7}) {
      SimulationEngine engine = new SimulationEngine(DemoScenario.factory(seed));
      for (int step = 0; step < 12_000; step++) { // 120 s
        engine.step();
        WorldSnapshot snapshot = engine.snapshot();
        for (DroneSnapshot drone : snapshot.drones()) {
          for (Obstacle building : snapshot.obstacles()) {
            assertFalse(building.contains(drone.position()), "seed " + seed + ": " + drone.id()
                + " is inside " + building.getId() + " at " + snapshot.time() + " s");
          }
        }
      }
    }
  }

  /** Each Elm St house's ridge height and width, from the town. */
  private static Map<String, List<Double>> elmStreet() {
    Map<String, List<Double>> houses = new LinkedHashMap<>();
    for (var obstacle : DemoScenario.town()) {
      if (obstacle instanceof Building house && house.name().startsWith("Elm St")) {
        houses.put(house.name(), List.of(house.max().z(), house.max().x() - house.min().x()));
      }
    }
    return houses;
  }

  @Test
  public void elmStreetAlternatesTallWideHousesAndLowNarrowOnes() {
    Map<String, List<Double>> expected = new LinkedHashMap<>();
    expected.put("Elm St 1", List.of(8.5, 10.0));
    expected.put("Elm St 2", List.of(6.5, 9.0));
    expected.put("Elm St 3", List.of(6.5, 9.0));
    expected.put("Elm St 4", List.of(8.5, 10.0));
    expected.put("Elm St 5", List.of(8.5, 10.0));
    expected.put("Elm St 6", List.of(6.5, 9.0));
    expected.put("Elm St 7", List.of(6.5, 9.0));
    expected.put("Elm St 8", List.of(8.5, 10.0));
    expected.put("Elm St 9", List.of(8.5, 10.0));
    expected.put("Elm St 10", List.of(6.5, 9.0));
    assertEquals(expected, elmStreet());
  }

  @Test
  public void calmAirIsAllowed() {
    SimulationEngine engine =
        new SimulationEngine(DemoScenario.factory(DemoScenario.DEFAULT_SEED, 0));
    assertEquals(0, engine.snapshot().time());
  }

  @Test
  public void theStrongestWindIsAllowed() {
    SimulationEngine engine =
        new SimulationEngine(DemoScenario.factory(DemoScenario.DEFAULT_SEED,
            DemoScenario.MAX_WIND));
    assertEquals(0, engine.snapshot().time());
  }

  @Test
  public void theDemoWithoutAWindGivenHasTheDefaultWind() {
    SimulationEngine byDefault = new SimulationEngine(
        clock -> DemoScenario.create(DemoScenario.DEFAULT_SEED, clock));
    SimulationEngine named = new SimulationEngine(
        DemoScenario.factory(DemoScenario.DEFAULT_SEED, DemoScenario.DEFAULT_WIND));
    for (int i = 0; i < 300; i++) {
      byDefault.step();
      named.step();
    }
    assertEquals(named.snapshot().drones(), byDefault.snapshot().drones());
  }

  @Test
  public void theCornerShopFacesItsPadAtTheWestEdgeOfTown() {
    Building shop = DemoScenario.town().stream().filter(o -> o instanceof Building)
        .map(o -> (Building) o).filter(b -> b.style() == Building.Style.SHOP).findFirst()
        .orElseThrow();
    assertEquals(DemoScenario.SHOP, shop.name());
    assertEquals(DemoScenario.SHOP_PAD.x(), (shop.min().x() + shop.max().x()) / 2, 1e-9);
    assertEquals(5, DemoScenario.SHOP_PAD.y() - shop.max().y(), 1e-9, "its pad is 5 m out front");
    assertEquals(0, DemoScenario.SHOP_PAD.z());
    assertTrue(shop.top() < 10, "low enough for every route at cruising height");
  }
}
