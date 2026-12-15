package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link FlightReport}, {@link DroneReport} and the report the engine gives. */
public class FlightReportTest {

  private static final DragArea DRAG = new DragArea(0.02, 0.05);

  private static Pilot pilot(String id, Vector3D start, FlightController controller) {
    Quadcopter drone = new Quadcopter(id, 1.5, 30, 0.3, DRAG, start);
    drone.takeOff();
    drone.climbComplete();
    return new Pilot(drone, controller);
  }

  private static void run(SimulationEngine engine, int steps) {
    for (int i = 0; i < steps; i++) {
      engine.step();
    }
  }

  private static DroneReport drone(String id, String state, boolean reached, String cause) {
    return new DroneReport(id, state, 10, 5, 3, reached, cause);
  }

  @Test
  public void theHeadlineCountsTargetsAndCrashes() {
    FlightReport report = new FlightReport(60, List.of(drone("a", "FLYING", true, ""),
        drone("b", "CRASHED", false, "hit Tower A"), drone("c", "LANDED", true, "")), false);

    assertEquals(2, report.targetsReached());
    assertEquals(1, report.crashes());
    assertEquals(30, report.totalDistance());
    assertEquals("2 of 3 drones reached their target, 1 crashed", report.headline());
    assertEquals("1 of 1 drones reached their target, none crashed",
        new FlightReport(1, List.of(drone("a", "LANDED", true, "")), true).headline());
  }

  @Test
  public void aDroneThatReachedItsTargetAndThenCrashedIsACrashNotASuccess() {
    FlightReport report = new FlightReport(21, List.of(
        drone("b1", "CRASHED", true, "hit the ground at 13.5 m/s"),
        drone("b2", "FLYING", true, "")), false);
    assertEquals(1, report.targetsReached());
    assertEquals("1 of 2 drones reached their target, 1 crashed", report.headline());
  }

  @Test
  public void theEngineReportsDistanceHeightAndAirTime() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(pilot("q1", new Vector3D(0, 0, 10),
            new HoverController(new Vector3D(10, 0, 10))))));

    run(engine, 2000);
    FlightReport report = engine.report();

    DroneReport q1 = report.drones().get(0);
    assertEquals(20, report.time(), 1e-9);
    assertFalse(report.finished(), "q1 is still hovering");
    assertEquals("FLYING", q1.state());
    assertTrue(q1.targetReached());
    assertTrue(q1.distance() >= 10 && q1.distance() < 13, "about 10 m flown: " + q1.distance());
    assertTrue(q1.maxAltitude() >= 10);
    assertEquals(20, q1.airTime(), 1e-9);
    assertEquals("", q1.crashCause());
    assertFalse(q1.crashed());
  }

  @Test
  public void aRunWhoseDronesAreStillParkedIsNotFinished() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(Pilot.onMission(new Quadcopter("q1", 1.5, 30, 0.3, DRAG, Vector3D.ZERO),
            new MissionPlan(List.of(new TakeOffStep(5)))))));

    assertFalse(engine.report().finished(), "nothing has flown yet at t = 0");
    engine.step();
    assertFalse(engine.report().finished(), "it is taking off");
  }

  @Test
  public void theStepADroneCrashesOnCountsInItsFlight() {
    Quadcopter drone = new Quadcopter("q1", 1.5, 30, 0.3, DRAG, new Vector3D(0, 0, 10));
    drone.takeOff();
    drone.climbComplete();
    List<Pilot> pilots = List.of(new Pilot(drone, NullFlightController.INSTANCE));
    FlightRecorder recorder = new FlightRecorder(pilots);

    for (int step = 1; step <= 100; step++) { // 1 m/s for 100 steps of 0.01 s
      drone.setPosition(new Vector3D(step * 0.01, 0, 10));
      if (step == 100) {
        drone.crash();
      }
      recorder.afterStep(step * 0.01, step * 0.01, pilots);
    }
    drone.setPosition(new Vector3D(1, 0, 5)); // the wreck falls: not flying any more
    recorder.afterStep(1.01, 1.01, pilots);

    DroneReport q1 = recorder.report(1.01, pilots).drones().get(0);
    assertEquals(1.0, q1.distance(), 1e-9);
    assertEquals(1.0, q1.airTime(), 1e-9);
  }

  @Test
  public void aCrashedRunIsFinishedAndGivesTheCause() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(pilot("q1", new Vector3D(0, 0, 5), new WaypointController(new Vector3D(20, 0, 5))),
            pilot("q2", new Vector3D(0, 5, 5), NullFlightController.INSTANCE)),
        List.of(Building.block("Wall", 10, 0, 2, 4, 20))));

    run(engine, 1500);
    FlightReport report = engine.report();

    assertTrue(report.finished());
    assertEquals("hit obstacle Wall", report.drones().get(0).crashCause());
    assertTrue(report.drones().get(1).crashCause().startsWith("hit the ground at "));
    assertEquals("0 of 2 drones reached their target, 2 crashed", report.headline());
    double airTime = report.drones().get(0).airTime();
    run(engine, 500);
    assertEquals(airTime, engine.report().drones().get(0).airTime(), "a wreck is not flying");
  }

  @Test
  public void theReportCannotBeChanged() {
    List<DroneReport> drones = new ArrayList<>(List.of(drone("a", "FLYING", true, "")));
    FlightReport report = new FlightReport(1, drones, false);
    drones.clear();

    assertEquals(1, report.drones().size());
    assertThrows(UnsupportedOperationException.class, () -> report.drones().clear());
  }

  @Test
  public void rejectsInvalidInput() {
    assertThrows(IllegalArgumentException.class, () -> new FlightReport(-1, List.of(), true));
    assertThrows(IllegalArgumentException.class,
        () -> new FlightReport(Double.NaN, List.of(), true));
    assertThrows(NullPointerException.class, () -> new FlightReport(1, null, true));
    assertThrows(NullPointerException.class,
        () -> new DroneReport(null, "FLYING", 0, 0, 0, false, ""));
    assertThrows(NullPointerException.class,
        () -> new DroneReport("a", null, 0, 0, 0, false, ""));
    assertThrows(NullPointerException.class,
        () -> new DroneReport("a", "FLYING", 0, 0, 0, false, null));
    assertThrows(IllegalArgumentException.class,
        () -> new DroneReport("a", "FLYING", -1, 0, 0, false, ""));
    assertThrows(IllegalArgumentException.class,
        () -> new DroneReport("a", "FLYING", 0, Double.NaN, 0, false, ""));
    assertThrows(IllegalArgumentException.class,
        () -> new DroneReport("a", "FLYING", 0, 0, Double.POSITIVE_INFINITY, false, ""));
  }
}
