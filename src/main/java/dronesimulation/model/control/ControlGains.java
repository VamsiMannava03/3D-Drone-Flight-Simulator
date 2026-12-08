package dronesimulation.model.control;

/**
 * The tuning of the shared control law: how strongly it reacts and how far it may push.
 *
 * <p>The gains turn errors into a wanted speed and a wanted acceleration, never into a force: the
 * control law multiplies by the drone's mass only at the very end, so a heavier drone with the same
 * thrust-to-weight ratio needs no retuning. {@link #DEFAULT} is tuned for the standard 0.01 s step.
 *
 * @param positionGain how fast to close a position error, in 1/s: the wanted speed is this gain
 *     times the distance to the target
 * @param velocityGain how hard to correct a speed error, in 1/s: the wanted acceleration is this
 *     gain times the speed error
 * @param integralGain how fast a lasting speed error builds up extra acceleration, in 1/s²; this
 *     is what cancels a steady push such as wind; {@code 0} turns it off
 * @param maxHorizontalSpeed the fastest the drone is asked to fly sideways, in m/s
 * @param maxVerticalSpeed the fastest the drone is asked to climb or sink, in m/s
 * @param maxTilt the largest angle between the thrust and straight up, in radians, more than
 *     {@code 0} and less than {@code pi / 2}
 */
public record ControlGains(double positionGain, double velocityGain, double integralGain,
    double maxHorizontalSpeed, double maxVerticalSpeed, double maxTilt) {

  /**
   * The standard tuning: {@code positionGain = 1 /s}, {@code velocityGain = 3 /s},
   * {@code integralGain = 1 /s²}, at most 5 m/s sideways and 2 m/s up or down, and at most 30° of
   * tilt.
   */
  public static final ControlGains DEFAULT =
      new ControlGains(1.0, 3.0, 1.0, 5.0, 2.0, Math.toRadians(30));

  /**
   * Creates a tuning and checks it.
   *
   * @throws IllegalArgumentException if a value is not finite, a gain or speed is not positive
   *     (the integral gain may be {@code 0}), or the tilt is not between 0 and pi / 2
   */
  public ControlGains {
    requirePositive("positionGain", positionGain);
    requirePositive("velocityGain", velocityGain);
    if (!Double.isFinite(integralGain) || integralGain < 0) {
      throw new IllegalArgumentException(
          "integralGain must be zero or positive and finite but was " + integralGain);
    }
    requirePositive("maxHorizontalSpeed", maxHorizontalSpeed);
    requirePositive("maxVerticalSpeed", maxVerticalSpeed);
    if (!(maxTilt > 0 && maxTilt < Math.PI / 2)) {
      throw new IllegalArgumentException(
          "maxTilt must be between 0 and pi / 2 radians but was " + maxTilt);
    }
  }

  private static void requirePositive(String name, double value) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be positive and finite but was " + value);
    }
  }
}
