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
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import dronesimulation.model.obstacles.BoxObstacle;
import dronesimulation.model.obstacles.Obstacle;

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
  public void anAddedDroneHasTheMassThrustAndBatteryAskedFor() {
    FleetEdits edits = FleetEdits.NONE.add(
        new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0.5, 2.25, 45, 120));
    DroneSnapshot u1 = start(edits.apply(MISSION)).drones().get(2);
    assertEquals(2.75, u1.mass(), 1e-9);
    assertEquals(45, u1.maxThrust(), 0);
    assertEquals(120, u1.batteryCapacity(), 0);
  }

  @Test
  public void renamingADroneKeepsEverythingElse() {
    Added asked = new Added(DroneType.HEXACOPTER, "new", -10, 5, 0.5, 3, 70, 90);
    assertEquals(new Added(DroneType.HEXACOPTER, "u4", -10, 5, 0.5, 3, 70, 90),
        asked.withId("u4"));
    assertThrows(IllegalArgumentException.class, () -> asked.withId("u 4"));
  }

  @Test
  public void withoutSpecsADroneHasItsTypesOwn() {
    Added hex = new Added(DroneType.HEXACOPTER, "u1", 0, 0, 0);
    assertEquals(DroneType.HEXACOPTER.mass(), hex.mass(), 0);
    assertEquals(DroneType.HEXACOPTER.maxThrust(), hex.maxThrust(), 0);
    assertEquals(DroneType.HEXACOPTER.batteryCapacity(), hex.battery(), 0);
    DroneSnapshot u1 = start(FleetEdits.NONE.add(hex).apply(MISSION)).drones().get(2);
    assertEquals(DroneType.HEXACOPTER.maxThrust(), u1.maxThrust(), 0);
    assertEquals(DroneType.HEXACOPTER.batteryCapacity(), u1.batteryCapacity(), 0);
  }

  @Test
  public void rejectsSpecsOutOfRangeWithClearMessages() {
    String mass = assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, -1, 30, 50)).getMessage();
    assertTrue(mass.contains("mass"), mass);
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 0, 30, 50));
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 20.01, 400, 50));
    String thrust = assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 1.5, 0, 50)).getMessage();
    assertTrue(thrust.contains("thrust"), thrust);
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 1.5, 400.01, 50));
    String battery = assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 1.5, 30, 0)).getMessage();
    assertTrue(battery.contains("battery"), battery);
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 1.5, 30, 500.01));
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, Double.NaN, 30, 50));
    // the largest allowed values are fine
    new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 20, 400, 500);
  }

  @Test
  public void aDroneTooHeavyForItsThrustIsRefused() {
    // 1.5 kg + 2 kg = 3.5 kg weighs 34.3 N, more than 30 N
    String message = assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 2)).getMessage();
    assertEquals("Too heavy to fly: 3.50 kg weighs 34.3 N, more than its 30.0 N of thrust",
        message);
    assertThrows(IllegalArgumentException.class,
        () -> new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0, 30 / 9.81, 30, 50));
    // more thrust lets it carry the same parcel
    new Added(DroneType.QUADCOPTER, "u1", 0, 0, 2, 1.5, 40, 50);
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

  private static final double QUAD = DroneType.QUADCOPTER.radius();

  /** A run with one drone, radius 0.5 m, whose pad is at the given point, and the obstacles. */
  private static WorldSnapshot padAt(double x, double y, List<Obstacle> obstacles) {
    DroneSnapshot other = new DroneSnapshot("q1", "Quadcopter", "IDLE", false, false,
        new Vector3D(x, y, 0), Vector3D.ZERO, Vector3D.ZERO, 0, 1, 0.5, 1.5,
        new Vector3D(x, y, 0), null);
    return new WorldSnapshot(0, 0, true, 1, List.of(other), obstacles, List.of(), List.of());
  }

  @Test
  public void addedListsTheDroneJustAdded() {
    Added u1 = new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0);
    assertEquals(List.of(u1), FleetEdits.NONE.add(u1).added());
  }

  @Test
  public void removedListsTheDemonstrationDroneTakenAway() {
    assertEquals(Set.of("q1"), FleetEdits.NONE.remove("q1").removed());
  }

  @Test
  public void theNextIdSkipsOneADroneInTheRunHas() {
    DroneSnapshot u1 = new DroneSnapshot("u1", "Quadcopter", "IDLE", false, false,
        Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO, 0, 1, 0.3, 1.5, Vector3D.ZERO, null);
    WorldSnapshot now = new WorldSnapshot(0, 0, true, 1, List.of(u1), List.of(), List.of(),
        List.of());
    assertEquals("u2", FleetEdits.NONE.nextId(now));
  }

  @Test
  public void theNextIdSkipsOneAlreadyAddedButNotYetFlying() {
    FleetEdits edits = FleetEdits.NONE.add(new Added(DroneType.QUADCOPTER, "u1", -10, 5, 0));
    assertEquals("u2", edits.nextId(start(MISSION)));
  }

  @Test
  public void aPadExactlyFarEnoughFromAnotherIsAllowed() {
    WorldSnapshot now = padAt(QUAD + 0.5 + 1, 0, List.of());
    assertEquals("", FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0), now));
  }

  @Test
  public void aPadHalfAMetreEastOfAnotherIsTooClose() {
    WorldSnapshot now = padAt(10.5, 10, List.of());
    assertTrue(FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", 10, 10, 0), now)
        .startsWith("Too close to q1"));
  }

  @Test
  public void aPadHalfAMetreNorthOfAnotherIsTooClose() {
    WorldSnapshot now = padAt(10, 10.5, List.of());
    assertTrue(FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", 10, 10, 0), now)
        .startsWith("Too close to q1"));
  }

  @Test
  public void aPadExactlyFarEnoughFromABuildingIsAllowed() {
    BoxObstacle wall = new BoxObstacle("Wall", new Vector3D(QUAD + 1, -5, 0),
        new Vector3D(QUAD + 3, 5, 10));
    WorldSnapshot now = padAt(50, 50, List.of(wall));
    assertEquals("", FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0), now));
  }

  @Test
  public void aPadJustInsideTheClearanceIsTooClose() {
    WorldSnapshot now = padAt(QUAD + 0.5 + 0.9, 0, List.of());
    assertTrue(FleetEdits.NONE.problem(new Added(DroneType.QUADCOPTER, "u1", 0, 0, 0), now)
        .startsWith("Too close to q1"));
  }
}
