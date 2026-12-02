package dronesimulation.model.physics;

import dronesimulation.model.Vector3D;
import java.util.Objects;

/**
 * Wind with the same air velocity everywhere and at all times.
 *
 * @param velocity the air velocity in m/s, not {@code null}
 */
public record ConstantWind(Vector3D velocity) implements WindField {

  /**
   * Creates a constant wind.
   *
   * @throws NullPointerException if the velocity is {@code null}
   */
  public ConstantWind {
    Objects.requireNonNull(velocity, "velocity must not be null");
  }

  /**
   * Creates a horizontal wind named the meteorological way, after where it comes from.
   *
   * <p>{@code from(Compass.WEST, 5)} is a west wind: it comes from the west and blows toward the
   * east, so its air velocity is {@code (5, 0, 0)}.
   *
   * @param from the direction the wind comes from, not {@code null}
   * @param speed the wind speed in m/s, finite and not negative
   * @return the wind
   * @throws NullPointerException if the direction is {@code null}
   * @throws IllegalArgumentException if the speed is negative or not finite
   */
  public static ConstantWind from(Compass from, double speed) {
    Objects.requireNonNull(from, "from must not be null");
    if (!Double.isFinite(speed) || speed < 0) {
      throw new IllegalArgumentException(
          "Wind speed must be finite and not negative but was " + speed);
    }
    // Adding ZERO turns -0.0 into 0.0, so a west wind equals (5, 0, 0) exactly
    return new ConstantWind(from.toward().scale(-speed).add(Vector3D.ZERO));
  }

  /**
   * Returns the same air velocity for every position.
   *
   * @param position the position in metres (ignored)
   * @return the constant air velocity
   */
  @Override
  public Vector3D airVelocityAt(Vector3D position) {
    return velocity;
  }
}
