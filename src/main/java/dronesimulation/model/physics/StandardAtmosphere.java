package dronesimulation.model.physics;

/**
 * Air that thins out exponentially with altitude: {@code rho(h) = rho0 * exp(-h / H)}.
 *
 * <p>{@code rho0} is the density at the ground and {@code H} the scale height, the climb over
 * which the density falls by a factor of {@code e}. With the defaults the air is about 1% thinner
 * at 100 m and about 11% thinner at 1000 m. Below the ground the density stays at {@code rho0}.
 *
 * <p>This is an isothermal model: it treats the temperature as constant, which is accurate enough
 * for the low altitudes drones fly at.
 */
public final class StandardAtmosphere implements Atmosphere {

  /** Air density at sea level, in kg/m³. */
  public static final double SEA_LEVEL_DENSITY = 1.225;

  /** Altitude over which the density falls by a factor of {@code e}, in metres. */
  public static final double SCALE_HEIGHT = 8500;

  private final double seaLevelDensity;
  private final double scaleHeight;

  /** Creates the standard atmosphere with {@link #SEA_LEVEL_DENSITY} and {@link #SCALE_HEIGHT}. */
  public StandardAtmosphere() {
    this(SEA_LEVEL_DENSITY, SCALE_HEIGHT);
  }

  /**
   * Creates an atmosphere with a custom ground density and scale height.
   *
   * @param seaLevelDensity the density at the ground in kg/m³, positive and finite
   * @param scaleHeight the scale height in metres, positive and finite
   * @throws IllegalArgumentException if either value is not positive and finite
   */
  public StandardAtmosphere(double seaLevelDensity, double scaleHeight) {
    if (!Double.isFinite(seaLevelDensity) || seaLevelDensity <= 0) {
      throw new IllegalArgumentException(
          "Sea-level density must be positive and finite but was " + seaLevelDensity);
    }
    if (!Double.isFinite(scaleHeight) || scaleHeight <= 0) {
      throw new IllegalArgumentException(
          "Scale height must be positive and finite but was " + scaleHeight);
    }
    this.seaLevelDensity = seaLevelDensity;
    this.scaleHeight = scaleHeight;
  }

  /**
   * Returns the density at the ground.
   *
   * @return {@code rho0} in kg/m³
   */
  public double getSeaLevelDensity() {
    return seaLevelDensity;
  }

  /**
   * Returns the scale height.
   *
   * @return {@code H} in metres
   */
  public double getScaleHeight() {
    return scaleHeight;
  }

  /**
   * Returns the density at an altitude.
   *
   * @param altitude the height above the ground in metres, finite; heights below zero count as
   *     zero
   * @return the density in kg/m³
   * @throws IllegalArgumentException if the altitude is not finite
   */
  @Override
  public double densityAt(double altitude) {
    if (!Double.isFinite(altitude)) {
      throw new IllegalArgumentException("Altitude must be finite but was " + altitude);
    }
    return seaLevelDensity * Math.exp(-Math.max(0, altitude) / scaleHeight);
  }
}
