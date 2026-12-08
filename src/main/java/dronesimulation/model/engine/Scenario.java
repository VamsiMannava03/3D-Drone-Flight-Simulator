package dronesimulation.model.engine;

import dronesimulation.model.physics.Force;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a simulation starts with: the forces acting on every body and the drones with their
 * controllers.
 *
 * @param forces the global forces, such as gravity and drag, in the order they are applied
 * @param pilots the drones and their controllers, in the order they are stepped
 */
public record Scenario(List<Force> forces, List<Pilot> pilots) {

  /**
   * Copies the lists and checks that no drone id is used twice.
   *
   * @throws NullPointerException if a list or an element is {@code null}
   * @throws IllegalArgumentException if two drones have the same id
   */
  public Scenario {
    forces = List.copyOf(forces);
    pilots = List.copyOf(pilots);
    Set<String> ids = new HashSet<>();
    for (Pilot pilot : pilots) {
      if (!ids.add(pilot.drone().getId())) {
        throw new IllegalArgumentException("Drone id used twice: " + pilot.drone().getId());
      }
    }
  }
}
