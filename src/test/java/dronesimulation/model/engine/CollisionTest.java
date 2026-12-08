package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for the collisions the {@link SimulationEngine} turns into crashes. */
public class CollisionTest {

  private static final DragArea DRAG = new DragArea(0.02, 0.05);

  private static Pilot pilot(String id, Vector3D start, FlightController controller) {
    Quadcopter drone = new Quadcopter(id, 1.5, 30, 0.3, DRAG, start);
    drone.takeOff();
    drone.climbComplete();
    return new Pilot(drone, controller);
  }

  private static SimulationEngine engine(List<Obstacle> obstacles, Pilot... pilots) {
    return new SimulationEngine(
        clock -> new Scenario(List.of(new Gravity()), List.of(pilots), obstacles));
  }

  private static void run(SimulationEngine engine, int steps) {
    for (int i = 0; i < steps; i++) {
      engine.step();
    }
  }

  private static List<String> lines(SimulationEngine engine) {
    return engine.getEvents().stream()
        .map(event -> event.droneId() + " " + event.kind() + " " + event.detail()).toList();
  }

  @Test
  public void flyingIntoABuildingIsACrashAndTheWreckFallsBesideIt() {
    Building wall = Building.block("Wall", 10, 0, 2, 20, 20);
    SimulationEngine engine = engine(List.of(wall),
        pilot("q1", new Vector3D(0, 0, 5), new WaypointController(new Vector3D(20, 0, 5))));

    run(engine, 1500);

    assertEquals(List.of("q1 COLLISION hit Wall", "q1 CRASHED hit Wall"), lines(engine));
    DroneSnapshot wreck = engine.snapshot().drones().get(0);
    assertEquals("CRASHED", wreck.state());
    assertEquals(0, wreck.position().z(), "the wreck fell to the ground");
    assertTrue(wreck.position().x() < 9, "it stopped at the wall, not inside it");
    assertEquals(Vector3D.ZERO, wreck.velocity());
  }

  @Test
  public void twoDronesThatMeetBothCrash() {
    SimulationEngine engine = engine(List.of(),
        pilot("a", new Vector3D(0, 0, 10), new WaypointController(new Vector3D(10, 0, 10))),
        pilot("b", new Vector3D(10, 0, 10), new WaypointController(new Vector3D(0, 0, 10))));

    run(engine, 1500);

    assertEquals(List.of("a COLLISION hit b", "b COLLISION hit a", "a CRASHED hit b",
        "b CRASHED hit a"), lines(engine));
    for (DroneSnapshot drone : engine.snapshot().drones()) {
      assertEquals(0, drone.position().z(), drone.id() + " fell to the ground");
    }
  }

  @Test
  public void aWreckThatFallsOntoARoofStaysOnIt() {
    Building house = Building.block("House", 0, 0, 10, 10, 8);
    SimulationEngine engine = engine(List.of(house),
        pilot("q1", new Vector3D(0, 0, 12), NullFlightController.INSTANCE));

    run(engine, 500);

    assertEquals(List.of("q1 COLLISION hit House", "q1 CRASHED hit House"), lines(engine));
    double z = engine.snapshot().drones().get(0).position().z();
    assertTrue(z >= 8 && z < 8.5, "it lies on the roof at " + z);
  }

  @Test
  public void dronesThatKeepApartFlyOn() {
    SimulationEngine engine = engine(List.of(Building.block("Far", 50, 50, 5, 5, 5)),
        pilot("a", new Vector3D(0, 0, 10), new WaypointController(new Vector3D(0, 10, 10))),
        pilot("b", new Vector3D(5, 0, 10), new WaypointController(new Vector3D(5, 10, 10))));

    run(engine, 1500);

    assertTrue(engine.getEvents().stream()
        .noneMatch(event -> event.kind() == FlightEvent.Kind.COLLISION));
    assertEquals("FLYING", engine.snapshot().drones().get(0).state());
  }

  @Test
  public void collisionsAreTheSameEveryRun() {
    SimulationEngine first = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(pilot("q1", new Vector3D(0, 0, 5),
            new WaypointController(new Vector3D(20, 0, 5)))),
        List.of(Building.block("Wall", 10, 0, 2, 20, 20))));
    run(first, 800);
    WorldSnapshot firstRun = first.snapshot();

    first.reset();
    run(first, 800);

    assertEquals(firstRun, first.snapshot());
  }
}
