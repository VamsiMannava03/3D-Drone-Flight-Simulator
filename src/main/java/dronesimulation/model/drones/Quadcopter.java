package dronesimulation.model.drones;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.DragArea;

/**
 * A four-rotor drone. Its only force is thrust.
 */
public final class Quadcopter extends AbstractDrone {

  /**
   * Creates an idle quadcopter at rest.
   *
   * @param id the unique id, not blank
   * @param mass the mass in kilograms, positive and finite
   * @param maxThrust the maximum thrust in newtons, positive and finite
   * @param radius the collision radius in metres, positive and finite
   * @param dragArea how much the drone resists the air, not {@code null}
   * @param position the starting position in metres, not {@code null}
   * @throws NullPointerException if any object argument is {@code null}
   * @throws IllegalArgumentException if the id is blank or a number is out of range
   */
  public Quadcopter(String id, double mass, double maxThrust, double radius, DragArea dragArea,
      Vector3D position) {
    super(id, mass, maxThrust, radius, dragArea, position);
  }
}
