package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.events.SimulationEvent;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.PickUpPayloadStep;
import dronesimulation.model.missions.TakeOffStep;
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

  @Test
  public void remembersWhereAPayloadCameDownBelowTheDrone() {
    Quadcopter q1 = flying("q1", new Vector3D(4, -2, 7));
    FlightRecorder recorder = new FlightRecorder(List.of(new Pilot(q1,
        NullFlightController.INSTANCE)));
    assertEquals(List.of(), recorder.parcels());

    recorder.onEvent(new SimulationEvent(SimulationEventType.PAYLOAD_DROPPED, 3, "q1", "0.5 kg"));
    recorder.onEvent(new SimulationEvent(SimulationEventType.PAYLOAD_DROPPED, 4, "zz", "1.0 kg"));

    assertEquals(List.of(new Vector3D(4, -2, 0)), recorder.parcels(), "an unknown drone adds none");
    assertEquals(FlightEvent.Kind.PAYLOAD_DROPPED, recorder.events().get(0).kind());
  }

  @Test
  public void aDroneOnTheGroundMidMissionKeepsTheRunGoing() {
    Quadcopter q1 = idle("q1", Vector3D.ZERO);
    Pilot pilot = Pilot.onMission(q1, new MissionPlan(List.of(new TakeOffStep(3),
        new LandStep(), new PickUpPayloadStep(new Payload(0.5)), new TakeOffStep(3),
        new LandStep())));
    SimulationEngine engine = engineWith(pilot);
    for (int i = 0; i < 6_000 && !engine.report().finished(); i++) {
      engine.step();
    }
    List<FlightEvent.Kind> kinds = kinds(engine.getEvents());
    assertTrue(engine.report().finished());
    assertEquals(2, kinds.stream().filter(k -> k == FlightEvent.Kind.LANDED).count(),
        kinds.toString());
    assertTrue(kinds.contains(FlightEvent.Kind.MISSION_COMPLETE), kinds.toString());
    assertEquals(0.5, engine.snapshot().drones().get(0).payload(), 0);
  }
}
