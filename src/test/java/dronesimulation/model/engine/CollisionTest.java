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
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Force;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.StandardAtmosphere;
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

    assertEquals(List.of("q1 COLLISION hit obstacle Wall", "q1 CRASHED hit obstacle Wall"),
        lines(engine));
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

    assertEquals(List.of("a COLLISION hit drone b", "a CRASHED hit drone b",
        "b COLLISION hit drone a", "b CRASHED hit drone a"), lines(engine));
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

    assertEquals(List.of("q1 COLLISION hit obstacle House", "q1 CRASHED hit obstacle House"),
        lines(engine));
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

  @Test
  public void everyDroneInATouchingGroupCrashes() {
    // a touches b and b touches c (reach 0.6 m); a and c are 0.97 m apart
    SimulationEngine engine = engine(List.of(),
        pilot("a", new Vector3D(0, 0, 10), NullFlightController.INSTANCE),
        pilot("b", new Vector3D(0.47, 0, 10), NullFlightController.INSTANCE),
        pilot("c", new Vector3D(0.97, 0, 10), NullFlightController.INSTANCE));

    engine.step();

    for (DroneSnapshot drone : engine.snapshot().drones()) {
      assertTrue(drone.crashed(), drone.id() + " crashed");
    }
  }

  @Test
  public void aDroneTouchingOneThatHitABuildingCrashesToo() {
    Building wall = Building.block("Wall", 10, 0, 2, 20, 20);
    SimulationEngine engine = engine(List.of(wall),
        pilot("a", new Vector3D(8.8, 0, 5), NullFlightController.INSTANCE),
        pilot("b", new Vector3D(8.3, 0, 5), NullFlightController.INSTANCE));

    engine.step();

    assertEquals(List.of("a COLLISION hit obstacle Wall", "a COLLISION hit drone b",
        "a CRASHED hit obstacle Wall", "b COLLISION hit drone a", "b CRASHED hit drone a"),
        lines(engine));
  }

  @Test
  public void aWreckFallsUnderTheFullForceOfGravity() {
    SimulationEngine engine = engine(List.of(),
        pilot("a", new Vector3D(0, 0, 20), NullFlightController.INSTANCE),
        pilot("b", new Vector3D(0.5, 0, 20), NullFlightController.INSTANCE));

    double landed = timeToLand(engine);

    // 20 m from rest: t = sqrt(2 * 20 / 9.81) = 2.02 s
    assertEquals(2.02, landed, 0.03);
  }

  @Test
  public void aWreckIsCarriedByTheWindAsItFalls() {
    Force windy = new AtmosphericDrag(new StandardAtmosphere(),
        new ConstantWind(new Vector3D(10, 0, 0)));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity(), windy),
        List.of(pilot("a", new Vector3D(0, 0, 20), NullFlightController.INSTANCE),
            pilot("b", new Vector3D(0.5, 0, 20), NullFlightController.INSTANCE)),
        List.of()));

    double landed = timeToLand(engine);

    assertTrue(landed > 2.05, "drag slows the fall: " + landed);
    assertTrue(engine.snapshot().drones().get(0).position().x() > 1, "and the wind moves it");
  }

  @Test
  public void aWreckBlownAgainstAWallStillFallsToTheGround() {
    Force windy = new AtmosphericDrag(new StandardAtmosphere(),
        new ConstantWind(new Vector3D(10, 0, 0)));
    Building wall = Building.block("Wall", 10, 0, 2, 20, 20);
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity(), windy),
        List.of(pilot("q1", new Vector3D(0, 0, 5), new WaypointController(new Vector3D(20, 0, 5)))),
        List.of(wall)));

    run(engine, 1500);

    DroneSnapshot wreck = engine.snapshot().drones().get(0);
    assertEquals("CRASHED", wreck.state());
    assertEquals(0, wreck.position().z(), "the wind holds it to the wall, but it still falls");
  }

  @Test
  public void collisionsAreCheckedAfterTheDronesMove() {
    // 0.31 m from the wall at 9 m, with a 0.3 m radius: clear now, touching after one step
    Pilot q1 = pilot("q1", new Vector3D(8.69, 0, 5), NullFlightController.INSTANCE);
    q1.drone().setVelocity(new Vector3D(3, 0, 0));
    SimulationEngine engine = engine(List.of(Building.block("Wall", 10, 0, 2, 20, 20)), q1);

    engine.step();

    assertTrue(engine.snapshot().drones().get(0).crashed(), "it crashed in the step it hit");
  }

  @Test
  public void aDroneThatCrashesWhileClimbingDoesNotKeepRising() {
    Pilot a = pilot("a", new Vector3D(0, 0, 10), NullFlightController.INSTANCE);
    a.drone().setVelocity(new Vector3D(0, 0, 3));
    SimulationEngine engine = engine(List.of(), a,
        pilot("b", new Vector3D(0.5, 0, 10), NullFlightController.INSTANCE));

    engine.step();

    DroneSnapshot wreck = engine.snapshot().drones().get(0);
    assertTrue(wreck.crashed());
    assertTrue(wreck.velocity().z() <= 0, "it only falls: " + wreck.velocity());
  }

  /** Runs until the first drone's wreck lies on the ground, and gives the time. */
  private static double timeToLand(SimulationEngine engine) {
    for (int step = 0; step < 1000; step++) {
      engine.step();
      DroneSnapshot wreck = engine.snapshot().drones().get(0);
      if (wreck.crashed() && wreck.position().z() == 0) {
        return engine.getTime();
      }
    }
    throw new AssertionError("the wreck never landed");
  }
}
