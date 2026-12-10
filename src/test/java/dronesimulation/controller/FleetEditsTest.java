package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.FleetEdits.Added;
import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.missions.DropPayloadStep;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.SimulationClock;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** Tests for {@link FleetEdits}. */
public class FleetEditsTest {

  private static final Function<SimulationClock, Scenario> MISSION =
      Demonstrations.MISSION.factory(DemoScenario.DEFAULT_SEED, 0);

  private static WorldSnapshot start(Function<SimulationClock, Scenario> factory) {
    return new SimulationEngine(factory).snapshot();
  }

  private static List<String> ids(WorldSnapshot snapshot) {
    return snapshot.drones().stream().map(DroneSnapshot::id).toList();
  }

  @Test
  public void noEditsKeepTheScenarioAsItIs() {
    assertSame(MISSION, FleetEdits.NONE.apply(MISSION));
  }

  @Test
  public void addsAParkedDroneWithItsPayload() {
    FleetEdits edits = FleetEdits.NONE.add(new Added(DroneType.HEXACOPTER, "u1", -10, 5, 0.5));
    WorldSnapshot start = start(edits.apply(MISSION));

    assertEquals(List.of("q1", "q2", "u1"), ids(start));
    DroneSnapshot u1 = start.drones().get(2);
    assertEquals("Hexacopter", u1.type());
    assertEquals("IDLE", u1.state());
    assertEquals(new Vector3D(-10, 5, 0), u1.position());
    assertEquals(DroneType.HEXACOPTER.mass() + 0.5, u1.mass(), 1e-9);
  }

  @Test
  public void anAddedDroneFliesAMissionAndDropsItsPayload() {
    FleetEdits edits = FleetEdits.NONE.add(new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0.5));
    SimulationEngine engine = new SimulationEngine(edits.apply(MISSION));
    engine.flyMission("u1", new MissionPlan(List.of(new TakeOffStep(10),
        new GoToStep(new Vector3D(-20, 5, 10)), new DropPayloadStep(), new LandStep())));
    for (int i = 0; i < 4000; i++) {
      engine.step();
    }
    DroneSnapshot u1 = engine.snapshot().drones().get(2);
    assertEquals("LANDED", u1.state());
    assertEquals(DroneType.QUADCOPTER.mass(), u1.mass(), 1e-9);
    assertTrue(engine.getEvents().stream().anyMatch(
        e -> e.droneId().equals("u1") && e.kind() == FlightEvent.Kind.PAYLOAD_DROPPED));
  }

  @Test
  public void removesADemonstrationsDroneOrAnAddedOne() {
    FleetEdits edits = FleetEdits.NONE.add(new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0))
        .remove("q1");
    assertEquals(List.of("q2", "u1"), ids(start(edits.apply(MISSION))));
    assertEquals(List.of("q2"), ids(start(edits.remove("u1").apply(MISSION))));
    assertEquals(List.of(), edits.remove("u1").added());
  }

  @Test
  public void theSameEditsGiveTheSameRun() {
    FleetEdits edits = FleetEdits.NONE.add(new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0));
    SimulationEngine a = new SimulationEngine(edits.apply(MISSION));
    SimulationEngine b = new SimulationEngine(edits.apply(MISSION));
    for (int i = 0; i < 1000; i++) {
      a.step();
      b.step();
    }
    assertEquals(a.snapshot().drones(), b.snapshot().drones());
  }

  @Test
  public void picksTheNextFreeId() {
    WorldSnapshot now = start(MISSION);
    assertEquals("u1", FleetEdits.NONE.nextId(now));
    FleetEdits edits = FleetEdits.NONE.add(new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0));
    assertEquals("u2", edits.nextId(start(edits.apply(MISSION))));
  }

  @Test
  public void saysWhyADroneCannotStandSomewhere() {
    WorldSnapshot now = start(MISSION);
    assertEquals("", FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0),
        now));
    assertTrue(FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", 0.5, 0, 0), now)
        .contains("q1"));
    assertTrue(FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", 30, 10, 0), now)
        .contains("Tower A"));
    assertTrue(FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "q2", -30, 5, 0), now)
        .contains("already"));
  }

  @Test
  public void rejectsDronesThatMakeNoSense() {
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.FIXED_WING, "u1", 0, 0, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u 1", 0, 0, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 151, 0, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, Double.NaN, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, -0.5));
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 6));
    assertThrows(NullPointerException.class, () -> FleetEdits.NONE.add(null));
    assertThrows(NullPointerException.class, () -> FleetEdits.NONE.remove(null));
    assertThrows(NullPointerException.class, () -> FleetEdits.NONE.apply(null));
  }
}
