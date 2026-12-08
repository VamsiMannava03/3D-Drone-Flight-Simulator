package dronesimulation.model.engine;

import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.Force;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a simulation starts with: the forces acting on every body, the drones with their
 * controllers, and the obstacles.
 *
 * @param forces the global forces, such as gravity and drag, in the order they are applied
 * @param pilots the drones and their controllers, in the order they are stepped
 * @param obstacles the obstacles, such as buildings
 */
public record Scenario(List<Force> forces, List<Pilot> pilots, List<Obstacle> obstacles) {

  /**
   * Copies the lists and checks that no drone id is used twice.
   *
   * @throws NullPointerException if a list or an element is {@code null}
   * @throws IllegalArgumentException if two drones have the same id
   */
  public Scenario {
    forces = List.copyOf(forces);
    pilots = List.copyOf(pilots);
    obstacles = List.copyOf(obstacles);
    Set<String> ids = new HashSet<>();
    for (Pilot pilot : pilots) {
      if (!ids.add(pilot.drone().getId())) {
        throw new IllegalArgumentException("Drone id used twice: " + pilot.drone().getId());
      }
    }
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
