package dronesimulation.model.control;

import dronesimulation.model.drones.Drone;
import java.util.Objects;

/**
 * A controller that keeps the motors off (Null Object pattern).
 *
 * <p>Always returns {@link ControlCommand#IDLE}, so code that needs a {@link FlightController}
 * works without null checks when a drone has no autopilot. A drone in the air with this controller
 * falls, as a drone with no pilot would. It never arrives, so a mission step must not wait on it
 * without a time limit. It still validates its arguments like any other controller.
 */
public final class NullFlightController implements FlightController {

  /** The single shared instance. */
  public static final NullFlightController INSTANCE = new NullFlightController();

  private NullFlightController() {
    // use INSTANCE
  }

  /**
   * Returns the idle command.
   *
   * @param drone the drone being controlled, not {@code null}
   * @param dt the time step in seconds, positive and finite
   * @return {@link ControlCommand#IDLE}
   * @throws NullPointerException if the drone is {@code null}
   * @throws IllegalArgumentException if {@code dt} is not positive and finite
   */
  @Override
  public ControlCommand decide(Drone drone, double dt) {
    Objects.requireNonNull(drone, "drone must not be null");
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("Time step must be positive and finite but was " + dt);
    }
    return ControlCommand.IDLE;
  }
}
