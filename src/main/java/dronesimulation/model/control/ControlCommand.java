package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import java.util.Objects;

/**
 * What a {@link FlightController} asks a drone to do for one step: how hard to push and in which
 * direction.
 *
 * <p>The drone turns a command into thrust as {@code direction * throttle * maxThrust}. Commands
 * are immutable and validated when created, so an invalid command can never reach a drone.
 * Controllers that compute a raw value outside the allowed range must clamp it themselves, for
 * example with {@link Math#clamp(double, double, double)}, so every clamp is visible in their
 * code.
 *
 * @param throttle the fraction of maximum thrust, from {@code 0} (motors off) to {@code 1} (full
 *     power)
 * @param direction the direction to push in; any non-zero vector is accepted and stored as a unit
 *     vector
 */
public record ControlCommand(double throttle, Vector3D direction) {

  /** Motors off, pointing straight up: {@code throttle = 0}, {@code direction = UP}. */
  public static final ControlCommand IDLE = new ControlCommand(0, Vector3D.UP);

  /**
   * Creates a command and normalizes its direction.
   *
   * @throws IllegalArgumentException if the throttle is not between 0 and 1 or not finite, or if
   *     the direction is the zero vector
   * @throws NullPointerException if the direction is {@code null}
   */
  public ControlCommand {
    if (!Double.isFinite(throttle) || throttle < 0 || throttle > 1) {
      throw new IllegalArgumentException(
          "Throttle must be between 0 and 1 but was " + throttle);
    }
    Objects.requireNonNull(direction, "direction must not be null");
    if (direction.magnitude() == 0) {
      throw new IllegalArgumentException("Direction must not be the zero vector");
    }
    direction = direction.normalize();
  }
}
