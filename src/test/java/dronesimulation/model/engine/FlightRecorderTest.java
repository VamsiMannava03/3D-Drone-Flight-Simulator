package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.events.SimulationEvent;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import java.util.List;
import org.junit.jupiter.api.Test;
import dronesimulation.controller.Demonstrations;

/** Tests for {@link FlightRecorder} and the event log the engine keeps. */
public class FlightRecorderTest {

  private static final DragArea DRAG = new DragArea(0.02, 0.05);

  private static Quadcopter idle(String id, Vector3D position) {
    return new Quadcopter(id, 1.5, 30, 0.3, DRAG, position);
  }

  private static Quadcopter flying(String id, Vector3D position) {
    Quadcopter drone = idle(id, position);
    drone.takeOff();
    drone.climbComplete();
    return drone;
  }

  private static SimulationEngine engineWith(Pilot... pilots) {
    return new SimulationEngine(clock -> new Scenario(List.of(new Gravity()), List.of(pilots)));
  }

  private static void run(SimulationEngine engine, int steps) {
    for (int i = 0; i < steps; i++) {
      engine.step();
    }
  }

  private static List<FlightEvent.Kind> kinds(List<FlightEvent> events) {
    return events.stream().map(FlightEvent::kind).toList();
  }

  @Test
  public void startingStatesAreNotEvents() {
    SimulationEngine engine = engineWith(
        new Pilot(flying("q1", new Vector3D(0, 0, 10)), NullFlightController.INSTANCE));

    assertEquals(List.of(), engine.getEvents());
    assertEquals(List.of(), engine.snapshot().events());
  }

  @Test
  public void writesTheSimulationsEventsIntoTheLog() {
    FlightRecorder recorder = new FlightRecorder(
        List.of(new Pilot(idle("q1", Vector3D.ZERO), NullFlightController.INSTANCE)));

    recorder.onEvent(new SimulationEvent(SimulationEventType.TOOK_OFF, 1, "q1", ""));
    recorder.onEvent(new SimulationEvent(SimulationEventType.LOW_BATTERY, 2, "q1", "20%"));
    recorder.onEvent(new SimulationEvent(SimulationEventType.LANDED, 5, "q1", ""));

    assertEquals(List.of(new FlightEvent(1, "q1", FlightEvent.Kind.TAKE_OFF, ""),
        new FlightEvent(2, "q1", FlightEvent.Kind.LOW_BATTERY, "20%"),
        new FlightEvent(5, "q1", FlightEvent.Kind.LANDED, "")), recorder.events());
  }

  @Test
  public void aCrashGivesWhatTheDroneHitFirst() {
    FlightRecorder recorder = new FlightRecorder(
        List.of(new Pilot(flying("q1", new Vector3D(0, 0, 10)), NullFlightController.INSTANCE)));

    recorder.onEvent(new SimulationEvent(SimulationEventType.COLLISION, 2, "q1",
        "hit obstacle Tower A"));
    recorder.onEvent(new SimulationEvent(SimulationEventType.COLLISION, 2, "q1", "hit drone q2"));
    recorder.onEvent(new SimulationEvent(SimulationEventType.CRASHED, 2, "q1", ""));

    assertEquals(new FlightEvent(2, "q1", FlightEvent.Kind.CRASHED, "hit obstacle Tower A"),
        recorder.events().get(2));
  }

  @Test
  public void aCrashWithNoCollisionGivesWhatTheDroneSaid() {
    FlightRecorder recorder = new FlightRecorder(
        List.of(new Pilot(flying("q1", new Vector3D(0, 0, 10)), NullFlightController.INSTANCE)));

    recorder.onEvent(new SimulationEvent(SimulationEventType.CRASHED, 2, "q1", ""));

    assertEquals(FlightRecorder.UNKNOWN_CAUSE, recorder.events().get(0).detail());
  }

  @Test
  public void aSoftDropEndsInALanding() {
    SimulationEngine engine = engineWith(
        new Pilot(flying("q1", new Vector3D(0, 0, 0.4)), NullFlightController.INSTANCE));

    run(engine, 100);

    // touching down from flight lands within the step, so only LANDED is seen
    assertEquals(List.of(FlightEvent.Kind.LANDED),
        kinds(engine.getEvents()));
  }

  @Test
  public void aHardFallIsOneCrash() {
    SimulationEngine engine = engineWith(
        new Pilot(flying("q1", new Vector3D(0, 0, 5)), NullFlightController.INSTANCE));

    run(engine, 300);

    assertEquals(List.of(FlightEvent.Kind.CRASHED), kinds(engine.getEvents()));
    assertTrue(engine.getEvents().get(0).detail().startsWith("hit the ground at "),
        engine.getEvents().get(0).detail());
    assertTrue(engine.getEvents().get(0).time() > 0.9, "a 5 m fall takes about a second");
  }

  @Test
  public void reachingTheTargetIsWrittenOnce() {
    SimulationEngine engine = engineWith(new Pilot(flying("q1", new Vector3D(0, 0, 10)),
        new HoverController(new Vector3D(0, 0, 12))));

    run(engine, 1500);

    assertEquals(List.of(FlightEvent.Kind.TARGET_REACHED), kinds(engine.getEvents()));
    assertEquals(engine.getEvents(), engine.snapshot().events());
  }

  @Test
  public void resetClearsTheEvents() {
    // a reset needs new drones every time, so the factory builds them
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(flying("q1", new Vector3D(0, 0, 0.4)),
            NullFlightController.INSTANCE))));
    run(engine, 100);

    engine.reset();

    assertEquals(List.of(), engine.getEvents());
  }

  @Test
  public void theEventsCannotBeChanged() {
    SimulationEngine engine = engineWith(
        new Pilot(flying("q1", new Vector3D(0, 0, 0.4)), NullFlightController.INSTANCE));
    run(engine, 100);

    assertThrows(UnsupportedOperationException.class, () -> engine.getEvents().clear());
    assertThrows(UnsupportedOperationException.class, () -> engine.snapshot().events().clear());
  }

  /** Runs the collisions demonstration until every drone has crashed. */
  private static SimulationEngine allCrashed() {
    SimulationEngine engine = new SimulationEngine(Demonstrations.COLLISIONS.factory(42, 0));
    while (engine.snapshot().drones().stream().anyMatch(d -> !d.crashed())) {
      engine.step();
    }
    return engine;
  }

  @Test
  public void aRunIsNotFinishedWhileAWreckIsStillFalling() {
    assertFalse(allCrashed().report().finished());
  }

  @Test
  public void aRunIsFinishedOnceEveryWreckHasComeToRest() {
    SimulationEngine engine = allCrashed();
    for (int i = 0; i < 500; i++) {
      engine.step();
    }
    assertTrue(engine.report().finished());
  }
}
