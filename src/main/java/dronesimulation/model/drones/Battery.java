package dronesimulation.model.drones;

/**
 * A drone battery whose energy use depends on throttle.
 *
 * <p>It starts full, or at a chosen charge. Each step it loses {@code throttle * fullThrottlePower * dt} joules and stops
 * at zero, so a drone holding against the wind, which needs more throttle, drains it faster.
 */
public final class Battery {

  private static final double JOULES_PER_WATT_HOUR = 3600;

  private final double capacity;
  private final double fullThrottlePower;
  private double energy;

  /**
   * Creates a full battery.
   *
   * @param capacity the energy it holds when full, in watt-hours, positive and finite
   * @param fullThrottlePower the power drawn at full throttle, in watts, positive and finite
   * @throws IllegalArgumentException if either value is not positive and finite
   */
  public Battery(double capacity, double fullThrottlePower) {
    this(capacity, fullThrottlePower, 1);
  }

  /**
   * Creates a battery charged to a level, such as one sent out half charged.
   *
   * @param capacity the energy it holds when full, in watt-hours, positive and finite
   * @param fullThrottlePower the power drawn at full throttle, in watts, positive and finite
   * @param level how full it starts, from 0.0 (empty) to 1.0 (full)
   * @throws IllegalArgumentException if the capacity or power is not positive and finite, or the
   *     level is outside 0.0 to 1.0
   */
  public Battery(double capacity, double fullThrottlePower, double level) {
    this.capacity = requirePositive("Capacity", capacity);
    this.fullThrottlePower = requirePositive("Full-throttle power", fullThrottlePower);
    if (!(level >= 0 && level <= 1)) {
      throw new IllegalArgumentException("Charge level must be from 0.0 to 1.0 but was " + level);
    }
    this.energy = capacity * JOULES_PER_WATT_HOUR * level;
  }

  /**
   * Uses energy for one time step.
   *
   * @param throttle the throttle during the step, from 0.0 to 1.0
   * @param dt the step length in seconds, positive and finite
   * @throws IllegalArgumentException if the throttle is outside 0.0 to 1.0 or {@code dt} is not
   *     positive and finite
   */
  public void drain(double throttle, double dt) {
    if (!(throttle >= 0 && throttle <= 1)) {
      throw new IllegalArgumentException("Throttle must be from 0.0 to 1.0 but was " + throttle);
    }
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("dt must be positive and finite but was " + dt);
    }
    energy = Math.max(0, energy - throttle * fullThrottlePower * dt);
  }

  /**
   * Returns the remaining energy as a fraction of the capacity.
   *
   * @return a value from 0.0 (empty) to 1.0 (full)
   */
  public double getLevel() {
    return energy / (capacity * JOULES_PER_WATT_HOUR);
  }

  /**
   * Returns whether the battery has no energy left.
   *
   * @return {@code true} if the level is 0
   */
  public boolean isEmpty() {
    return energy == 0;
  }

  /**
   * Returns the capacity.
   *
   * @return the energy held when full, in watt-hours
   */
  public double getCapacity() {
    return capacity;
  }

  private static double requirePositive(String name, double value) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be positive and finite but was " + value);
    }
    return value;
  }
}
