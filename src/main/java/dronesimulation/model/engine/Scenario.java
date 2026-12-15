package dronesimulation.model.engine;

import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.Force;
import dronesimulation.model.world.NoFlyZone;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * What a simulation starts with: the forces acting on every body, the drones with their
 * controllers, the obstacles and the no-fly zones.
 *
 * @param forces the global forces, such as gravity and drag, in the order they are applied
 * @param pilots the drones and their controllers, in the order they are stepped
 * @param obstacles the obstacles, such as buildings
 * @param zones the no-fly zones, which drones are told about entering and leaving; no two with
 *     the same id
 * @param returnHomeHeight if positive, a drone on a mission is sent home when its battery runs low
 *     (FR16), by a {@link dronesimulation.model.world.ReturnHomePolicy} that climbs to this
 *     height in metres first, so it should clear every obstacle on the way; 0 for no return home.
 *     Drones that start in the air and planes are never sent home.
 */
public record Scenario(List<Force> forces, List<Pilot> pilots, List<Obstacle> obstacles,
    List<NoFlyZone> zones, double returnHomeHeight) {

  /**
   * Creates a scenario whose drones are not sent home on low battery.
   *
   * @param forces the global forces
   * @param pilots the drones and their controllers
   * @param obstacles the obstacles
   * @param zones the no-fly zones
   */
  public Scenario(List<Force> forces, List<Pilot> pilots, List<Obstacle> obstacles,
      List<NoFlyZone> zones) {
    this(forces, pilots, obstacles, zones, 0);
  }

  /**
   * Copies the lists and checks that no drone id is used twice and that no two drones share a
   * controller, since a controller keeps state, such as its integral, for one drone. The
   * stateless {@link NullFlightController} may be shared.
   *
   * @throws NullPointerException if a list or an element is {@code null}
   * @throws IllegalArgumentException if two drones have the same id or the same controller, two
   *     zones the same id, or the return-home height is negative or not finite
   */
  public Scenario {
    if (!Double.isFinite(returnHomeHeight) || returnHomeHeight < 0) {
      throw new IllegalArgumentException(
          "Return-home height must be 0 or more and finite but was " + returnHomeHeight);
    }
    forces = List.copyOf(forces);
    pilots = List.copyOf(pilots);
    obstacles = List.copyOf(obstacles);
    zones = List.copyOf(zones);
    Set<String> zoneIds = new HashSet<>();
    for (NoFlyZone zone : zones) {
      if (!zoneIds.add(zone.id())) {
        throw new IllegalArgumentException("No-fly zone id used twice: " + zone.id());
      }
    }
    Set<String> ids = new HashSet<>();
    Set<FlightController> controllers = Collections.newSetFromMap(new IdentityHashMap<>());
    for (Pilot pilot : pilots) {
      if (!ids.add(pilot.drone().getId())) {
        throw new IllegalArgumentException("Drone id used twice: " + pilot.drone().getId());
      }
      if (pilot.controller() != NullFlightController.INSTANCE
          && !controllers.add(pilot.controller())) {
        throw new IllegalArgumentException("Drone " + pilot.drone().getId()
            + " shares its controller with another drone; give each drone its own");
      }
    }
  }

  /**
   * A scenario with no no-fly zones.
   *
   * @param forces the global forces
   * @param pilots the drones and their controllers
   * @param obstacles the obstacles
   */
  public Scenario(List<Force> forces, List<Pilot> pilots, List<Obstacle> obstacles) {
    this(forces, pilots, obstacles, List.of());
  }

  /**
   * A scenario with no obstacles.
   *
   * @param forces the global forces
   * @param pilots the drones and their controllers
   */
  public Scenario(List<Force> forces, List<Pilot> pilots) {
    this(forces, pilots, List.of());
  }
}
