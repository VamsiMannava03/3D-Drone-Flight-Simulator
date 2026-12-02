package dronesimulation.model.physics;

/**
 * A clock that counts fixed simulation steps.
 *
 * <p>The time is {@code steps * dt}, computed from a step counter instead of adding {@code dt}
 * again and again, so no rounding error builds up: after 100 steps of 0.01 s it is exactly 1.0 s.
 * The simulation loop calls {@link #advance()} once at the end of every step and {@link #reset()}
 * when the run restarts. Pausing means not stepping; a faster speed means more steps per frame, so
 * the clock needs to know about neither.
 */
public final class StepClock implements SimulationClock {

  private final double timeStep;
  private long steps;

  /** Creates a clock with the standard step of {@link PhysicsConstants#TIME_STEP}. */
  public StepClock() {
    this(PhysicsConstants.TIME_STEP);
  }

  /**
   * Creates a clock with a custom step.
   *
   * @param timeStep the length of one step in seconds, positive and finite
   * @throws IllegalArgumentException if the step is not positive and finite
   */
  public StepClock(double timeStep) {
    if (!Double.isFinite(timeStep) || timeStep <= 0) {
      throw new IllegalArgumentException(
          "Time step must be positive and finite but was " + timeStep);
    }
    this.timeStep = timeStep;
  }

  @Override
  public double now() {
    return steps * timeStep;
  }

  /** Moves the clock forward by one step. */
  public void advance() {
    steps++;
  }

  /** Sets the clock back to time zero. */
  public void reset() {
    steps = 0;
  }

  /**
   * Returns how many steps have passed since the start or the last reset.
   *
   * @return the step count, never negative
   */
  public long getStepCount() {
    return steps;
  }

  /**
   * Returns the length of one step.
   *
   * @return the step in seconds
   */
  public double getTimeStep() {
    return timeStep;
  }
}
