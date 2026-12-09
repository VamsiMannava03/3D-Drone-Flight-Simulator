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
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import java.util.List;
import org.junit.jupiter.api.Test;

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

    assertNotEquals(SPOT, drone(engine, "q1").target());
    assertTrue(engine.getEvents().isEmpty());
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
}
