package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.DemoScenario;
import dronesimulation.model.Vector3D;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import java.util.List;
import org.junit.jupiter.api.Test;
import dronesimulation.model.missions.LandStep;
import java.util.ArrayList;

/** Tests for {@link SimulationEngine#flyTo} and {@link SimulationEngine#seek}. */
public class OrdersTest {

  private static final Vector3D SPOT = new Vector3D(-10, -10, 12);

  private static SimulationEngine demo() {
    return new SimulationEngine(DemoScenario.factory(DemoScenario.DEFAULT_SEED));
  }

  private static void run(SimulationEngine engine, int steps) {
    for (int i = 0; i < steps; i++) {
      engine.step();
    }
  }

  /** A scenario with one drone already flying at 10 m and one tall building, Wall. */
  private static SimulationEngine oneFlying() {
    return new SimulationEngine(clock -> {
      Quadcopter q1 = new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
          new Vector3D(0, 0, 10));
      q1.takeOff();
      q1.climbComplete();
      return new Scenario(List.of(new Gravity()),
          List.of(new Pilot(q1, NullFlightController.INSTANCE)),
          List.of(Building.block("Wall", 10, 0, 2, 20, 20)));
    });
  }

  private static DroneSnapshot drone(SimulationEngine engine, String id) {
    return engine.snapshot().drones().stream().filter(d -> d.id().equals(id)).findFirst()
        .orElseThrow();
  }

  @Test
  public void aSentDroneFliesThereAndTheLogSaysSo() {
    SimulationEngine engine = demo();
    run(engine, 100);

    assertTrue(engine.flyTo("q1", SPOT));
    run(engine, 3000);

    assertEquals(SPOT, drone(engine, "q1").target());
    assertTrue(drone(engine, "q1").position().subtract(SPOT).magnitude() < 1);
    List<FlightEvent> q1 = engine.getEvents().stream()
        .filter(e -> e.droneId().equals("q1")).toList();
    assertEquals(new FlightEvent(1, "q1", FlightEvent.Kind.ORDERED, "to (-10, -10, 12)"),
        q1.get(0));
    assertEquals(FlightEvent.Kind.TARGET_REACHED, q1.get(1).kind());
  }

  @Test
  public void seekingBackReplaysTheSameRunWithTheOrders() {
    SimulationEngine engine = demo();
    run(engine, 500);
    engine.flyTo("q3", SPOT);
    run(engine, 1500);
    WorldSnapshot end = engine.snapshot();

    engine.seek(2);
    assertEquals(200, engine.snapshot().steps());
    engine.seek(20);

    assertEquals(end, engine.snapshot());
  }

  @Test
  public void seekingAheadRunsTheSteps() {
    SimulationEngine straight = demo();
    run(straight, 1234);
    SimulationEngine jumped = demo();

    jumped.seek(12.34);

    assertEquals(straight.snapshot(), jumped.snapshot());
  }

  @Test
  public void aNewOrderAfterSeekingBackDropsTheLaterOnes() {
    SimulationEngine engine = demo();
    run(engine, 1000);
    engine.flyTo("q1", SPOT);
    run(engine, 500);

    engine.seek(5);
    Vector3D elsewhere = new Vector3D(30, 30, 25);
    engine.flyTo("q1", elsewhere);
    engine.seek(15);

    assertEquals(elsewhere, drone(engine, "q1").target());
  }

  @Test
  public void resetForgetsTheOrders() {
    SimulationEngine engine = demo();
    engine.flyTo("q1", SPOT);

    engine.reset();
    run(engine, 10);
    SimulationEngine fresh = demo();
    run(fresh, 10);

    assertNotEquals(SPOT, drone(engine, "q1").target());
    // only the new run's events: the demo's plane takes off at once
    assertEquals(fresh.getEvents(), engine.getEvents());
  }

  @Test
  public void aPlaneSentWhileTakingOffFliesThereThenFinishesItsMission() {
    SimulationEngine engine = demo();
    run(engine, 500);
    assertEquals("TAKING_OFF", drone(engine, "p1").state());

    assertTrue(engine.flyTo("p1", new Vector3D(-150, -150, 30)));
    assertEquals(new Vector3D(-150, -150, 30), drone(engine, "p1").target());
    double closest = closestTo(engine, "p1", -150, -150, 20000);

    assertTrue(closest < 60, "it reached the point: " + closest + " m");
    DroneSnapshot plane = drone(engine, "p1");
    assertEquals("LANDED", plane.state(), "then it went back to its mission and landed");
    assertFalse(plane.crashed());
  }

  @Test
  public void aPlaneSentLowGoesAtItsLaunchHeight() {
    SimulationEngine engine = demo();
    run(engine, 1500); // it flies its mission at 30 m

    assertTrue(engine.flyTo("p1", new Vector3D(-200, -100, 4)));

    assertEquals(new Vector3D(-200, -100, 15), drone(engine, "p1").target());
    assertTrue(engine.getEvents().getLast().detail().endsWith("then back to its mission"),
        engine.getEvents().getLast().detail());
  }

  /** Runs the engine and returns how close the drone came to (x, y) across the ground. */
  private static double closestTo(SimulationEngine engine, String id, double x, double y,
      int steps) {
    double closest = Double.MAX_VALUE;
    for (int i = 0; i < steps; i++) {
      engine.step();
      Vector3D p = drone(engine, id).position();
      closest = Math.min(closest, Math.hypot(p.x() - x, p.y() - y));
    }
    return closest;
  }

  @Test
  public void aLandingPlaneTakesNoOrderAndLands() {
    SimulationEngine engine = demo();
    run(engine, 4000);
    assertEquals("LANDING", drone(engine, "p1").state());

    assertFalse(engine.flyTo("p1", new Vector3D(-150, -150, 30)));
    run(engine, 3000);

    assertEquals("LANDED", drone(engine, "p1").state());
    assertTrue(engine.getEvents().stream().noneMatch(e -> e.kind() == FlightEvent.Kind.ORDERED));
  }

  @Test
  public void aCrashedDroneTakesNoOrders() {
    SimulationEngine engine = new SimulationEngine(clock -> {
      Quadcopter falling = new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
          new Vector3D(0, 0, 5));
      falling.takeOff();
      falling.climbComplete();
      return new Scenario(List.of(new Gravity()),
          List.of(new Pilot(falling, NullFlightController.INSTANCE)));
    });
    run(engine, 300); // a 5 m fall with no thrust is a crash

    assertEquals("CRASHED", drone(engine, "q1").state());
    assertFalse(engine.flyTo("q1", SPOT));
    assertEquals("CRASHED", drone(engine, "q1").state());
  }

  @Test
  public void seekingBackOneStepGivesThatStepOfTheSameRun() {
    SimulationEngine engine = demo();
    run(engine, 99);
    WorldSnapshot before = engine.snapshot();
    engine.step();

    engine.seek(0.99);

    assertEquals(before, engine.snapshot());
  }

  @Test
  public void aDroneCannotBeSentIntoABuilding() {
    SimulationEngine engine = demo();

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> engine.flyTo("q3", new Vector3D(30, 10, 10))); // the middle of Tower A

    assertTrue(e.getMessage().contains("Tower A"), e.getMessage());
    assertTrue(engine.getEvents().isEmpty(), "no order was given");
  }

  @Test
  public void rejectsInvalidOrders() {
    SimulationEngine engine = demo();

    assertThrows(IllegalArgumentException.class, () -> engine.flyTo("nobody", SPOT));
    assertThrows(IllegalArgumentException.class,
        () -> engine.flyTo("q1", new Vector3D(0, 0, 1)));
    assertThrows(NullPointerException.class, () -> engine.flyTo(null, SPOT));
    assertThrows(NullPointerException.class, () -> engine.flyTo("q1", null));
    assertThrows(IllegalArgumentException.class, () -> engine.seek(-1));
    assertThrows(IllegalArgumentException.class, () -> engine.seek(Double.NaN));
  }

  @Test
  public void aDroneCanBeSentDownToTheLowestAltitude() {
    SimulationEngine engine = oneFlying();

    assertTrue(engine.flyTo("q1",
        new Vector3D(-10, -10, SimulationEngine.MIN_ORDER_ALTITUDE)));
    assertThrows(IllegalArgumentException.class, () -> engine.flyTo("q1",
        new Vector3D(-10, -10, SimulationEngine.MIN_ORDER_ALTITUDE - 0.01)));
  }

  @Test
  public void aPointTooCloseToABuildingIsRefusedToo() {
    SimulationEngine engine = oneFlying();

    // outside the wall, which starts at x = 9, but nearer than the drone's 0.3 m radius
    assertThrows(IllegalArgumentException.class,
        () -> engine.flyTo("q1", new Vector3D(8.8, 0, 10)));
    assertTrue(engine.flyTo("q1", new Vector3D(8.6, 0, 10)));
  }

  @Test
  public void sendingADroneOnAMissionAbortsTheMission() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(Pilot.onMission(new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
            Vector3D.ZERO), new MissionPlan(List.of(new TakeOffStep(30), new HoverStep(60)))))));
    run(engine, 100); // taking off, still far below 30 m

    assertTrue(engine.flyTo("q1", SPOT));
    run(engine, 1500);

    assertEquals("FLYING", drone(engine, "q1").state(), "the take-off was ended");
    assertTrue(drone(engine, "q1").position().subtract(SPOT).magnitude() < 1);
  }

  @Test
  public void seekingBackKeepsAnOrderGivenAtTheStart() {
    SimulationEngine engine = oneFlying();
    engine.flyTo("q1", SPOT);
    run(engine, 200);

    engine.seek(1);

    assertEquals(SPOT, drone(engine, "q1").target());
  }

  @Test
  public void aReplayedOrderIsLoggedAfterTheEventsOfItsStep() {
    // the take-off comes through the event bus, at the end of the step it happens in
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(Pilot.onMission(new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
            Vector3D.ZERO), new MissionPlan(List.of(new TakeOffStep(30)))))));
    while (engine.getEvents().isEmpty()) {
      engine.step(); // until a step has an event, then order straight after it
    }
    assertEquals(FlightEvent.Kind.TAKE_OFF, engine.getEvents().get(0).kind());
    assertTrue(engine.flyTo("q1", SPOT));
    run(engine, 500);
    List<FlightEvent> live = engine.getEvents();
    double end = engine.getTime();

    engine.seek(0);
    engine.seek(end);

    assertEquals(live, engine.getEvents(), "the same log, in the same order");
    assertEquals(FlightEvent.Kind.ORDERED, live.get(1).kind(), "after the step's event");
  }

  @Test
  public void seekingFarPastTheRunIsRefused() {
    SimulationEngine engine = demo();
    run(engine, 100);

    assertThrows(IllegalArgumentException.class, () -> engine.seek(1e7));
    engine.seek(1 + SimulationEngine.MAX_SEEK_AHEAD); // up to the limit is fine
    assertEquals(1 + SimulationEngine.MAX_SEEK_AHEAD, engine.getTime(), 1e-9);
  }

  @Test
  public void seekingAheadFromPartWayCarriesOnTheSameRun() {
    SimulationEngine straight = demo();
    run(straight, 3000);
    SimulationEngine jumped = demo();
    jumped.seek(5);
    jumped.flyTo("q2", SPOT);
    SimulationEngine replayed = demo();
    replayed.seek(5);
    replayed.flyTo("q2", SPOT);
    replayed.seek(1);

    jumped.seek(30);
    replayed.seek(30);

    assertEquals(jumped.snapshot(), replayed.snapshot());
    assertNotEquals(straight.snapshot(), jumped.snapshot(), "the order changed the flight");
  }

  @Test
  public void aResetForgetsTheOrdersOfTheLastRun() {
    SimulationEngine engine = oneFlying();
    run(engine, 100);
    engine.flyTo("q1", SPOT);
    engine.reset();

    run(engine, 200);

    assertNotEquals(SPOT, drone(engine, "q1").target());
  }

  @Test
  public void twoOrdersGivenAtOneStepAreBothGivenAgainAfterASeek() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
            Vector3D.ZERO), NullFlightController.INSTANCE))));
    run(engine, 10);
    MissionPlan hop = new MissionPlan(List.of(new TakeOffStep(5), new HoverStep(1),
        new LandStep()));
    engine.flyMission("q1", hop);
    engine.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(8), new LandStep())));
    run(engine, 100);
    List<FlightEvent> before = engine.getEvents();

    engine.seek(0);
    engine.seek(1.1);

    assertEquals(before, engine.getEvents());
  }

  @Test
  public void seekingToNowRepeatsNoEvents() {
    SimulationEngine engine = demo();
    run(engine, 300);
    List<Object> heard = new ArrayList<>();
    engine.subscribe(heard::add);

    engine.seek(engine.getTime());

    assertEquals(List.of(), heard);
  }

  @Test
  public void aDroneInAScenarioWithoutAirDragCanBeGivenAMission() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
            Vector3D.ZERO), NullFlightController.INSTANCE))));
    engine.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(5), new LandStep())));
    run(engine, 100);
    assertEquals("TAKING_OFF", drone(engine, "q1").state());
  }

  @Test
  public void aWreckThatFallsOntoARoofLiesStillThere() {
    // q1 hovers above Wall's 20 m roof with no controller, so it drops onto it and crashes
    SimulationEngine engine = new SimulationEngine(clock -> {
      Quadcopter q1 = new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
          new Vector3D(10, 0, 23));
      q1.takeOff();
      q1.climbComplete();
      return new Scenario(List.of(new Gravity()),
          List.of(new Pilot(q1, NullFlightController.INSTANCE)),
          List.of(Building.block("Wall", 10, 0, 2, 20, 20)));
    });
    run(engine, 300);
    assertEquals(Vector3D.ZERO, drone(engine, "q1").velocity());
  }
}
