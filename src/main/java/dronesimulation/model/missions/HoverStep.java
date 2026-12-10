package dronesimulation.model.missions;

import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;

/**
 * Holds the drone where it is for a set time.
 */
public final class HoverStep implements MissionStep {

  // Allows for rounding when many small time steps are added up.
  private static final double TIME_EPSILON = 1e-9;

  private final double duration;
  private FlightController controller = NullFlightController.INSTANCE;
  private double elapsed;

  /**
   * Creates the step.
   *
   * @param duration how long to hover, in seconds, positive and finite
   * @throws IllegalArgumentException if the duration is not positive and finite
   */
  public HoverStep(double duration) {
    if (!Double.isFinite(duration) || duration <= 0) {
      throw new IllegalArgumentException(
          "Duration must be positive and finite but was " + duration);
    }
    this.duration = duration;
  }

  /**
   * Returns how long to hover.
   *
   * @return the duration in seconds
   */
  public double getDuration() {
    return duration;
  }

  /**
   * Returns whether the drone can hover: a fixed-wing drone cannot.
   *
   * @param drone the drone, not {@code null}
   * @return {@code false} for a drone with a wing
   */
  @Override
  public boolean isValidFor(Drone drone) {
    return !Planes.isPlane(drone);
  }

  /** Holds the position the drone is at when the step starts. */
  @Override
  public void start(Drone drone) {
    controller = new HoverController(drone.getPosition());
    elapsed = 0;
  }

  @Override
  public void execute(Drone drone, double dt) {
    elapsed += dt;
  }

  @Override
  public boolean isComplete(Drone drone) {
    return elapsed >= duration - TIME_EPSILON;
  }

  @Override
  public MissionStep copy() {
    return new HoverStep(duration);
  }

  @Override
  public FlightController controller() {
    return controller;
  }
}
