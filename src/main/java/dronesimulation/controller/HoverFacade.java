package dronesimulation.controller;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.FlightReport;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.events.SimulationListener;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionValidator;
import dronesimulation.model.physics.SimulationClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * The one entry point the views use to run the simulation (Facade pattern).
 *
 * <p>Views call these methods for the buttons and keys they offer, and read the simulation only
 * through {@link #snapshot()}. They never touch the model directly.
 */
public final class HoverFacade {

  private SimulationEngine engine;
  private final List<SimulationListener> listeners = new ArrayList<>();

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
   * Runs the same run again from the beginning: the same drones, wind and seed, with the
   * user's orders (missions and points) given again at the moments they were first given, so
   * the run is identical (FR19).
   *
   * @return the snapshot at the start
   */
  public WorldSnapshot rerun() {
    engine.seek(0);
    return engine.snapshot();
  }

  /**
   * Starts the run again from the beginning and forgets the orders given to its drones, so it
   * plays as the scenario alone would.
   *
   * @return the snapshot of the fresh run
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
   * the listener stays subscribed across {@link #reset()} and {@link #load(Function)}.
   *
   * @param listener the listener, not {@code null}
   * @throws NullPointerException if the listener is {@code null}
   */
  public void subscribe(SimulationListener listener) {
    engine.subscribe(listener);
    listeners.add(listener);
  }

  /**
   * Takes a read-only copy of the simulation.
   *
   * @return the snapshot
   */
  public WorldSnapshot snapshot() {
    return engine.snapshot();
  }

  /**
   * Reports how every drone's flight has gone so far, for the outcome card.
   *
   * @return the report
   */
  public FlightReport report() {
    return engine.report();
  }

  /**
   * Sends a flying drone to a point, as the user asked.
   *
   * @param droneId the drone
   * @param point where to fly
   * @return {@code true} if the drone took the order, {@code false} if it is not flying
   * @throws IllegalArgumentException if no drone has that id, or the point is too low or inside
   *     or touching a building
   */
  public boolean flyTo(String droneId, Vector3D point) {
    return engine.flyTo(droneId, point);
  }

  /**
   * Checks a mission against a drone as it is now, for the mission editor.
   *
   * @param droneId the drone
   * @param plan the mission
   * @return the steps the drone cannot fly, in order; empty if it can fly them all
   * @throws IllegalArgumentException if no drone has that id
   */
  public List<MissionValidator.Problem> checkMission(String droneId, MissionPlan plan) {
    return engine.checkMission(droneId, plan);
  }

  /**
   * Gives a drone a mission to fly from now on, as the user asked.
   *
   * @param droneId the drone
   * @param plan the mission
   * @throws IllegalArgumentException if no drone has that id, or the drone cannot fly the
   *     mission; the message says why
   */
  public void flyMission(String droneId, MissionPlan plan) {
    engine.flyMission(droneId, plan);
  }

  /**
   * Goes to a moment of the run, replaying it exactly.
   *
   * @param time the simulated time to go to, in seconds
   * @return the snapshot at that moment
   * @throws IllegalArgumentException if the time is negative, not finite or more than
   *     {@link SimulationEngine#MAX_SEEK_AHEAD} past the furthest time reached
   */
  public WorldSnapshot seek(double time) {
    engine.seek(time);
    return engine.snapshot();
  }

  /**
   * Starts a new run of another scenario, keeping the pause, the speed and the listeners.
   *
   * @param scenarioFactory builds the new scenario
   * @return the first snapshot of the new run
   * @throws NullPointerException if the factory is {@code null} or returns {@code null}
   */
  public WorldSnapshot load(Function<SimulationClock, Scenario> scenarioFactory) {
    SimulationEngine next = new SimulationEngine(scenarioFactory);
    next.setTimeScale(engine.getTimeScale());
    if (engine.isPaused()) {
      next.pause();
    }
    listeners.forEach(next::subscribe); // the log and the policies keep listening
    engine = next;
    return engine.snapshot();
  }
}
