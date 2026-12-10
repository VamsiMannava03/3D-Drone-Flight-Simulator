package dronesimulation.model.control;

import dronesimulation.model.physics.PhysicsConstants;

/**
 * The tuning of a fixed-wing controller: how fast and how steeply it flies, and how hard it
 * corrects each error.
 *
 * <p>The defaults suit a 2 kg foam-trainer drone that stalls near 9.6 m/s: it cruises at 15 m/s,
 * banks at most 45 degrees, climbs or sinks at most 3 m/s and climbs straight ahead to 15 m after
 * a launch before it turns. The gains are proportional gains per second: the course gain on the
 * course error, the height gain from height error to climb rate, the climb gain on the climb-rate
 * error and the speed gain on the airspeed error.
 *
 * @param cruiseSpeed the airspeed to fly at, in m/s, positive and finite
 * @param maxBankAngle the steepest bank in a turn, in radians, above 0 and below {@code pi / 2}
 * @param maxClimbRate the fastest climb or sink, in m/s, positive and finite
 * @param launchHeight the height to climb to after a launch before turning, in metres, positive
 *     and finite
 * @param courseGain the gain on the course error, per second, positive and finite
 * @param heightGain the gain from height error to climb rate, per second, positive and finite
 * @param climbGain the gain on the climb-rate error, per second, positive and finite
 * @param speedGain the gain on the airspeed error, per second, positive and finite
 */
public record FixedWingGains(double cruiseSpeed, double maxBankAngle, double maxClimbRate,
    double launchHeight, double courseGain, double heightGain, double climbGain,
    double speedGain) {

  /** The defaults: 15 m/s, 45 degrees of bank, 3 m/s climb, 15 m launch height. */
  public static final FixedWingGains DEFAULT =
      new FixedWingGains(15, Math.toRadians(45), 3, 15, 1.2, 0.5, 1.5, 0.6);

  /**
   * Creates the tuning.
   *
   * @throws IllegalArgumentException if a value is not positive and finite, or the bank angle is
   *     not below {@code pi / 2}
   */
  public FixedWingGains {
    requirePositive("Cruise speed", cruiseSpeed);
    requirePositive("Max bank angle", maxBankAngle);
    requirePositive("Max climb rate", maxClimbRate);
    requirePositive("Launch height", launchHeight);
    requirePositive("Course gain", courseGain);
    requirePositive("Height gain", heightGain);
    requirePositive("Climb gain", climbGain);
    requirePositive("Speed gain", speedGain);
    if (maxBankAngle >= Math.PI / 2) {
      throw new IllegalArgumentException(
          "Max bank angle must be below pi/2 but was " + maxBankAngle);
    }
  }

  /**
   * Returns the tightest circle the drone can turn at cruise speed in a steady wind. Downwind its
   * ground speed is the cruise speed plus the wind, and at the steepest bank it turns on a radius
   * of {@code (V + W)^2 / (g tan(bank))}, so a smaller circle is blown out on that side. At
   * exactly this radius it already drifts out a little; leave a margin, such as 15 percent.
   *
   * @param windSpeed the wind speed in m/s, finite and not negative; add room for gusts, such as
   *     twice their strength
   * @return the radius in metres
   * @throws IllegalArgumentException if the wind speed is negative or not finite
   */
  public double minimumRadius(double windSpeed) {
    if (!Double.isFinite(windSpeed) || windSpeed < 0) {
      throw new IllegalArgumentException(
          "Wind speed must be finite and not negative but was " + windSpeed);
    }
    double groundSpeed = cruiseSpeed + windSpeed;
    return groundSpeed * groundSpeed / (PhysicsConstants.GRAVITY * Math.tan(maxBankAngle));
  }

  private static void requirePositive(String name, double value) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be positive and finite but was " + value);
    }
  }
}
