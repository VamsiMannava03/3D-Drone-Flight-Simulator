package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Force;
import dronesimulation.model.physics.Gravity;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link Scenario}, {@link Pilot}, {@link WorldSnapshot} and {@link DroneSnapshot}. */
public class ScenarioTest {

  private static Quadcopter drone(String id) {
    return new Quadcopter(id, 1.5, 30, 0.3, DragArea.NONE, new Vector3D(1, 2, 3));
  }

  private static Pilot pilot(String id) {
    return new Pilot(drone(id), NullFlightController.INSTANCE);
  }

  @Test
  public void aScenarioCopiesItsLists() {
    List<Force> forces = new ArrayList<>(List.of(new Gravity()));
    List<Pilot> pilots = new ArrayList<>(List.of(pilot("a"), pilot("b")));

    Scenario scenario = new Scenario(forces, pilots);
    forces.clear();
    pilots.clear();

    assertEquals(1, scenario.forces().size());
    assertEquals(2, scenario.pilots().size());
    assertThrows(UnsupportedOperationException.class, () -> scenario.pilots().clear());
  }

  @Test
  public void aScenarioRejectsDuplicateIdsAndNulls() {
    assertThrows(IllegalArgumentException.class,
        () -> new Scenario(List.of(), List.of(pilot("a"), pilot("a"))));
    assertThrows(NullPointerException.class, () -> new Scenario(null, List.of()));
    assertThrows(NullPointerException.class, () -> new Scenario(List.of(), null));
  }

  @Test
  public void aPilotNeedsADroneAndAController() {
    assertThrows(NullPointerException.class,
        () -> new Pilot(null, NullFlightController.INSTANCE));
    assertThrows(NullPointerException.class, () -> new Pilot(drone("a"), null));
  }

  @Test
  public void aDroneSnapshotCopiesTheDrone() {
    Quadcopter drone = drone("q1");
    drone.setVelocity(new Vector3D(0, 1, 0));
    drone.setThrottle(0.4);

    DroneSnapshot snapshot = DroneSnapshot.of(drone, Vector3D.ZERO, new Vector3D(5, 5, 5));
    drone.setPosition(Vector3D.ZERO);

    assertEquals(new DroneSnapshot("q1", "Quadcopter", "IDLE", false, false, new Vector3D(1, 2, 3),
        new Vector3D(0, 1, 0), new Vector3D(0, 0, 12), 0.4, 1.0, 0.3, 1.5, Vector3D.ZERO,
        new Vector3D(5, 5, 5), "", 30, DroneType.QUADCOPTER.newBattery().getCapacity(), 0),
        snapshot);
  }

  @Test
  public void aDroneSnapshotSaysWhetherTheDroneFliesOrHasCrashed() {
    Quadcopter drone = drone("q1");
    assertFalse(DroneSnapshot.of(drone, Vector3D.ZERO, null).active());
    drone.takeOff();
    drone.climbComplete();
    DroneSnapshot flying = DroneSnapshot.of(drone, Vector3D.ZERO, null);
    assertTrue(flying.active());
    assertFalse(flying.crashed());
    drone.crash();
    DroneSnapshot crashed = DroneSnapshot.of(drone, Vector3D.ZERO, null);
    assertFalse(crashed.active());
    assertTrue(crashed.crashed());
  }

  @Test
  public void aWorldSnapshotCopiesItsLists() {
    List<DroneSnapshot> drones =
        new ArrayList<>(List.of(DroneSnapshot.of(drone("a"), Vector3D.ZERO, null)));
    List<Obstacle> obstacles = new ArrayList<>(List.of(Building.block("B", 0, 0, 2, 2, 5)));

    WorldSnapshot snapshot = new WorldSnapshot(1.5, 150, true, 2, drones, obstacles);
    drones.clear();
    obstacles.clear();

    assertEquals(1, snapshot.drones().size());
    assertEquals(1, snapshot.obstacles().size());
    assertNull(snapshot.drones().get(0).target());
    assertThrows(UnsupportedOperationException.class, () -> snapshot.drones().clear());
    assertThrows(UnsupportedOperationException.class, () -> snapshot.obstacles().clear());
  }

  @Test
  public void aWorldSnapshotWithoutAWindHasCalmAir() {
    assertEquals(Vector3D.ZERO, new WorldSnapshot(0, 0, false, 1, List.of(), List.of()).wind());
  }

  @Test
  public void aWorldSnapshotKeepsItsWindAndNeedsOne() {
    Vector3D wind = new Vector3D(5, 1, 0.2);
    assertEquals(wind, new WorldSnapshot(0, 0, false, 1, List.of(), List.of(), List.of(),
        List.of(), wind).wind());
    assertThrows(NullPointerException.class, () -> new WorldSnapshot(0, 0, false, 1, List.of(),
        List.of(), List.of(), List.of(), null));
  }

  @Test
  public void aScenarioWithoutObstaclesHasAnEmptyList() {
    Scenario scenario = new Scenario(List.of(new Gravity()), List.of(pilot("a")));
    Scenario withTown = new Scenario(List.of(), List.of(),
        List.of(Building.block("B", 0, 0, 2, 2, 5)));

    assertTrue(scenario.obstacles().isEmpty());
    assertEquals(1, withTown.obstacles().size());
  }

  @Test
  public void twoDronesCannotShareAController() {
    HoverController shared = new HoverController(new Vector3D(0, 0, 10));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new Scenario(List.of(), List.of(new Pilot(drone("a"), shared),
            new Pilot(drone("b"), shared))));
    assertTrue(e.getMessage().contains("b"), e.getMessage());
    new Scenario(List.of(), List.of(new Pilot(drone("a"), NullFlightController.INSTANCE),
        new Pilot(drone("b"), NullFlightController.INSTANCE)));
  }

  @Test
  public void aSnapshotGivesTheMassForTheStatusPanel() {
    assertEquals(1.5, DroneSnapshot.of(drone("q1"), Vector3D.ZERO, null).mass());
  }
}
