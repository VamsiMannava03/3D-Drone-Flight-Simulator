package dronesimulation.model.drones;

/**
 * Cargo a drone can carry, such as a package to deliver.
 *
 * @param mass the mass in kilograms, positive and finite
 */
public record Payload(double mass) {

  /**
   * Creates a payload.
   *
   * @throws IllegalArgumentException if the mass is not positive and finite
   */
  public Payload {
    if (!Double.isFinite(mass) || mass <= 0) {
      throw new IllegalArgumentException(
          "Payload mass must be positive and finite but was " + mass);
    }
  }
}
