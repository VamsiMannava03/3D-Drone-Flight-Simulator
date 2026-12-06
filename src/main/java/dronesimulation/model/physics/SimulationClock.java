package dronesimulation.model.physics;

/**
 * Supplies the current simulation time.
 *
 * <p>Parts of the model that change over time, such as {@link GustyWind}, read the time from here
 * instead of keeping their own, so the whole simulation shares one clock. The simulation loop owns
 * the clock and advances it; {@link StepClock} is the standard implementation.
 */
@FunctionalInterface
public interface SimulationClock {

  /**
   * Returns the current simulation time.
   *
   * @return the time in seconds since the start of the run, never negative
   */
  double now();
}
