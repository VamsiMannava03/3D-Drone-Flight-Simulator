package dronesimulation.model.control;

import dronesimulation.model.drones.Drone;

/**
 * The autopilot of a drone: decides each step how hard and in which direction the drone should
 * push (Strategy pattern).
 *
 * <p>Hover, altitude hold, waypoint and return-to-home are separate implementations, so a drone's
 * behaviour can be swapped mid-flight without changing the drone. A controller only reads the
 * drone and returns a {@link ControlCommand}; it never changes the drone itself. Applying the
 * command and moving the drone is the job of the simulation loop and the physics engine.
 *
 * <p>Implementations must be deterministic: the same drone state and history give the same
 * command, with no randomness and no dependence on wall-clock time.
 *
 * <p>Not to be confused with the MVC controller in {@code dronesimulation.controller}, which turns
 * user input into commands on the model.
 */
@FunctionalInterface
public interface FlightController {

  /**
   * Decides what the drone should do for the next step. Called once per simulation step.
   *
   * @param drone the drone being controlled, not {@code null}; only read, never modified
   * @param dt the time step in seconds, positive and finite
   * @return the command for this step, never {@code null}
   * @throws NullPointerException if the drone is {@code null}
   * @throws IllegalArgumentException if {@code dt} is not positive and finite
   */
  ControlCommand decide(Drone drone, double dt);

  /**
   * Returns whether the controller has reached its goal, so a mission can move to its next step.
   * Controllers with no end point, such as hover, never arrive.
   *
   * @param drone the drone being controlled
   * @return {@code true} when the goal is reached; {@code false} by default
   */
  default boolean hasArrived(Drone drone) {
    return false;
  }

  /**
   * Clears any memory the controller keeps between steps, such as an accumulated error. Called
   * when the controller is assigned to a drone again or the simulation is reset. Does nothing by
   * default.
   */
  default void reset() {
    // stateless by default
  }
}
