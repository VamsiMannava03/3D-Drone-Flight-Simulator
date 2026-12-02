package dronesimulation.model.physics;

/**
 * Air with the same density at every altitude.
 *
 * <p>Useful for tests and simple scenarios. With a density of zero it models a vacuum.
 */
public final class UniformAtmosphere implements Atmosphere {

  private final double density;

  /**
   * Creates air with a fixed density.
   *
   * @param density the density in kg/m³, finite and not negative
   * @throws IllegalArgumentException if the density is negative or not finite
   */
  public UniformAtmosphere(double density) {
    if (!Double.isFinite(density) || density < 0) {
      throw new IllegalArgumentException(
          "Density must be finite and not negative but was " + density);
    }
    this.density = density;
  }

  /**
   * Returns the same density for every altitude.
   *
   * @param altitude the height above the ground in metres (ignored)
   * @return the fixed density in kg/m³
   */
  @Override
  public double densityAt(double altitude) {
    return density;
  }
}
