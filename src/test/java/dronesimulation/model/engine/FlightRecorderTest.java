package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link FlightRecorder} and the events the engine gives. */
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
  public void writesDownEachLifecycleChangeOnce() {
    Quadcopter drone = idle("q1", Vector3D.ZERO);
    List<Pilot> pilots = List.of(new Pilot(drone, NullFlightController.INSTANCE));
    FlightRecorder recorder = new FlightRecorder(pilots);

    drone.takeOff();
    recorder.afterStep(1, pilots);
    recorder.afterStep(2, pilots);
    drone.climbComplete();
    recorder.afterStep(3, pilots);
    drone.land();
    recorder.afterStep(4, pilots);
    drone.onGroundContact(0.5);
    recorder.afterStep(5, pilots);

    assertEquals(List.of(FlightEvent.Kind.TAKE_OFF, FlightEvent.Kind.LANDING,
        FlightEvent.Kind.LANDED), kinds(recorder.events()));
    assertEquals(1, recorder.events().get(0).time());
    assertEquals(5, recorder.events().get(2).time());
  }

  @Test
  public void aCrashGivesTheCauseTheEngineNamed() {
    Quadcopter drone = flying("q1", new Vector3D(0, 0, 10));
    List<Pilot> pilots = List.of(new Pilot(drone, NullFlightController.INSTANCE));
    FlightRecorder recorder = new FlightRecorder(pilots);

    recorder.crashCause("q1", "hit Tower A");
    drone.crash();
    recorder.afterStep(2, pilots);

    assertEquals(new FlightEvent(2, "q1", FlightEvent.Kind.CRASHED, "hit Tower A"),
        recorder.events().get(0));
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

    assertEquals(List.of(new FlightEvent(engine.getEvents().get(0).time(), "q1",
        FlightEvent.Kind.CRASHED, "hit the ground too fast")), engine.getEvents());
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
}
