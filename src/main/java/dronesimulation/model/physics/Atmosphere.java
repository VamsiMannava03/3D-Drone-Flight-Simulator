package dronesimulation.model.physics;

/**
 * Supplies the density of the air at an altitude.
 *
 * <p>{@link AtmosphericDrag} uses it so that drag gets weaker as a body climbs into thinner air.
 */
@FunctionalInterface
public interface Atmosphere {

  /**
   * Returns the air density at an altitude.
   *
   * @param altitude the height above the ground in metres
   * @return the density in kg/m³, never negative
   */
  double densityAt(double altitude);
}
