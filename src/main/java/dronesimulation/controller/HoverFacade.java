package dronesimulation.controller;

import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.events.SimulationListener;
import java.util.Objects;

/**
 * The one entry point the views use to run the simulation (Facade pattern).
 *
 * <p>Views call these methods for the buttons and keys they offer, and read the simulation only
 * through {@link #snapshot()}. They never touch the model directly.
 */
public final class HoverFacade {

  private final SimulationEngine engine;

  /**
   * Wraps an engine.
   *
   * @param engine the simulation, not {@code null}
   * @throws NullPointerException if the engine is {@code null}
   */
  public HoverFacade(SimulationEngine engine) {
    this.engine = Objects.requireNonNull(engine, "engine must not be null");
  }

  /**
   * Moves the simulation on by the real time since the last frame.
   *
   * @param realSeconds the real time that passed, in seconds, not negative and finite
   * @return the snapshot after moving on
   * @throws IllegalArgumentException if the time is negative or not finite
   */
  public WorldSnapshot advance(double realSeconds) {
    engine.advance(realSeconds);
    return engine.snapshot();
  }

  /**
   * Pauses a running simulation or resumes a paused one.
   *
   * @return {@code true} if the simulation is now paused
   */
  public boolean togglePause() {
    if (engine.isPaused()) {
      engine.resume();
    } else {
      engine.pause();
    }
    return engine.isPaused();
  }

  /**
   * Runs one fixed step, for stepping through a paused simulation.
   *
   * @return the snapshot after the step
   */
  public WorldSnapshot stepOnce() {
    engine.step();
    return engine.snapshot();
  }

  /**
   * Starts the scenario again from the beginning.
   *
   * @return the snapshot of the fresh start
   */
  public WorldSnapshot reset() {
    engine.reset();
    return engine.snapshot();
  }

  /**
   * Sets the speed.
   *
   * @param timeScale simulated seconds per real second, from
   *     {@link SimulationEngine#MIN_TIME_SCALE} to {@link SimulationEngine#MAX_TIME_SCALE}
   * @throws IllegalArgumentException if the speed is out of range
   */
  public void setSpeed(double timeScale) {
    engine.setTimeScale(timeScale);
  }

  /**
   * Adds a listener for the simulation's events, such as take-off, landing and low battery, for
   * the event log, the status panel and the policies. Events arrive at the end of each step, and
   * the listener stays subscribed across {@link #reset()}.
   *
   * @param listener the listener, not {@code null}
   * @throws NullPointerException if the listener is {@code null}
   */
  public void subscribe(SimulationListener listener) {
    engine.subscribe(listener);
  }

  /**
   * Takes a read-only copy of the simulation.
   *
   * @return the snapshot
   */
  public WorldSnapshot snapshot() {
    return engine.snapshot();
  }
}
