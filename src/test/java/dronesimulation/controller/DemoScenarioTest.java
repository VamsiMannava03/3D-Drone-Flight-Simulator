package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import org.junit.jupiter.api.Test;

/** Tests for {@link DemoScenario}. */
public class DemoScenarioTest {

  private static SimulationEngine demo(long seed) {
    return new SimulationEngine(DemoScenario.factory(seed));
  }

  @Test
  public void startsWithFourDronesOnTheirPadsAndATown() {
    WorldSnapshot start = demo(DemoScenario.DEFAULT_SEED).snapshot();

    assertEquals(4, start.drones().size());
    for (DroneSnapshot d : start.drones()) {
      assertEquals(0, d.position().z());
      assertEquals(d.position(), d.home());
      assertEquals("FLYING", d.state());
    }
    assertEquals(16, DemoScenario.town().size());
    assertTrue(start.obstacles().stream().allMatch(o -> o instanceof Building));
  }

  @Test
  public void theDronesTakeOffAndFlyTowardsTheirTargets() {
    SimulationEngine engine = demo(DemoScenario.DEFAULT_SEED);

    for (int i = 0; i < 1000; i++) {
      engine.step();
    }

    for (DroneSnapshot d : engine.snapshot().drones()) {
      assertEquals("FLYING", d.state(), d.id() + " is still flying");
      assertTrue(d.position().z() > 5, d.id() + " climbed: " + d.position());
    }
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
}
