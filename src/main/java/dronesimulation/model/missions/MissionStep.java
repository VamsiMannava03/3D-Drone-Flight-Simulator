package dronesimulation.model.missions;

import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.drones.Drone;

/**
 * One step of a mission, such as take off, go to a point, hover, drop a payload or land (Command
 * pattern).
 *
 * <p>A mission runs its steps in order. When a step becomes current it is started once, which is
 * where it changes the drone's lifecycle or payload. Then, each simulation step, it is executed
 * and its {@link #controller()} flies the drone, until it reports that it is complete.
 */
public interface MissionStep {

  /**
   * Checks whether the given drone is able to perform this step.
   *
   * @param drone the drone to check, not {@code null}
   * @return {@code true} if the drone can perform this step
   */
  boolean isValidFor(Drone drone);

  /**
   * Starts this step. Called once, when the step becomes current, before it is executed.
   *
   * @param drone the drone to act on, not {@code null}
   * @throws IllegalStateException if the drone cannot do this step in its current state
   */
  default void start(Drone drone) {
    // nothing to set up
  }

  /**
   * Starts this step knowing the air the drone flies in, so a plane's controllers get the real
   * wind. Called by {@link MissionRunner} instead of {@link #start(Drone)}; by default it ignores
   * the air and calls that.
   *
   * @param drone the drone to act on, not {@code null}
   * @param air the atmosphere and wind the drone flies in, not {@code null}
   * @throws IllegalStateException if the drone cannot do this step in its current state
   */
  default void start(Drone drone, AirData air) {
    start(drone);
  }

  /**
   * Runs one simulation step of this command on the drone.
   *
   * @param drone the drone to act on, not {@code null}
   * @param dt the time step in seconds, positive and finite
   */
  void execute(Drone drone, double dt);

  /**
   * Returns a fresh copy of this step with no progress, so each run has its own.
   *
   * @return a new step with the same settings, or this step if it keeps no state
   */
  MissionStep copy();

  /**
   * Returns the controller that flies the drone during this step.
   *
   * @return the controller, never {@code null}
   */
  FlightController controller();

  /**
   * Checks whether this step has finished.
   *
   * @param drone the drone performing the step, not {@code null}
   * @return {@code true} once the step is done
   */
  boolean isComplete(Drone drone);
}
