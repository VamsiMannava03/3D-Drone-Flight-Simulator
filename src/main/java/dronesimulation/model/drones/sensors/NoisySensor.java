package dronesimulation.model.drones.sensors;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Objects;
import java.util.Random;

/**
 * Adds random noise to another sensor's readings (Decorator pattern).
 *
 * <p>Each reading adds independent Gaussian noise to x, y and z, so two reads in the same step give
 * different values: read once per step. The noise comes from the given generator, so a seeded
 * generator gives the same readings on every run. Sensors that share a generator draw from one
 * stream in turn.
 */
public final class NoisySensor implements Sensor {

  private final Sensor sensor;
  private final double sigma;
  private final Random random;

  /**
   * Wraps a sensor.
   *
   * @param sensor the sensor to add noise to, not {@code null}
   * @param sigma the standard deviation of the noise in the sensor's units, finite and not negative
   * @param random the seeded generator to draw noise from, not {@code null}
   * @throws NullPointerException if the sensor or generator is {@code null}
   * @throws IllegalArgumentException if sigma is negative or not finite
   */
  public NoisySensor(Sensor sensor, double sigma, Random random) {
    this.sensor = Objects.requireNonNull(sensor, "sensor must not be null");
    if (!Double.isFinite(sigma) || sigma < 0) {
      throw new IllegalArgumentException(
          "Sigma must be finite and not negative but was " + sigma);
    }
    this.sigma = sigma;
    this.random = Objects.requireNonNull(random, "random must not be null");
  }

  @Override
  public Vector3D read(Drone drone) {
    double x = random.nextGaussian() * sigma;
    double y = random.nextGaussian() * sigma;
    double z = random.nextGaussian() * sigma;
    return sensor.read(drone).add(new Vector3D(x, y, z));
  }
}
