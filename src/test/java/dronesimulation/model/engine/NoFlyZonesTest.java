package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.DemoScenario;
import dronesimulation.model.Vector3D;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.world.NoFlyZone;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for the no-fly zones the {@link SimulationEngine} watches. */
public class NoFlyZonesTest {

  private static final NoFlyZone HOSPITAL = new NoFlyZone("hospital", 20, 0, 5, 30);

  /** One drone flying from x = 0 through the hospital zone to x = 40, at 10 m. */
  private static SimulationEngine across() {
    return new SimulationEngine(clock -> {
      Quadcopter q1 = new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
          new Vector3D(0, 0, 10));
      q1.takeOff();
      q1.climbComplete();
      return new Scenario(List.of(new Gravity()),
          List.of(new Pilot(q1, new WaypointController(new Vector3D(40, 0, 10)))), List.of(),
          List.of(HOSPITAL));
    });
  }

  @Test
  public void aDroneFlyingThroughAZoneIsLoggedGoingInAndOut() {
    SimulationEngine engine = across();

    for (int i = 0; i < 3000; i++) {
      engine.step();
    }

    List<String> zoneEvents = engine.getEvents().stream()
        .filter(e -> e.kind() == FlightEvent.Kind.ZONE_ENTERED
            || e.kind() == FlightEvent.Kind.ZONE_EXITED)
        .map(e -> e.kind() + " " + e.detail()).toList();
    assertEquals(List.of("ZONE_ENTERED hospital", "ZONE_EXITED hospital"), zoneEvents);
  }

  @Test
  public void theSnapshotCarriesTheZones() {
    assertEquals(List.of(HOSPITAL), across().snapshot().zones());
    assertEquals(List.of(), new WorldSnapshot(0, 0, false, 1, List.of(), List.of()).zones());
  }

  @Test
  public void theDemoHasAHospitalZoneThatNoDroneCrossesOnItsOwn() {
    SimulationEngine demo = new SimulationEngine(DemoScenario.factory(DemoScenario.DEFAULT_SEED));
    assertEquals("hospital", demo.snapshot().zones().get(0).id());

    for (int i = 0; i < 3000; i++) {
      demo.step();
    }

    assertTrue(demo.getEvents().stream()
        .noneMatch(e -> e.kind() == FlightEvent.Kind.ZONE_ENTERED));
  }

  @Test
  public void twoZonesCannotShareAnId() {
    assertThrows(IllegalArgumentException.class, () -> new Scenario(List.of(), List.of(),
        List.of(), List.of(HOSPITAL, new NoFlyZone("hospital", 0, 0, 1, 1))));
  }
}
