package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.events.EventBus;
import dronesimulation.model.events.SimulationListener;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.PhysicsEngine;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StepClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Runs the simulation in fixed steps of {@link PhysicsConstants#TIME_STEP} seconds.
 *
 * <p>Each step, every active drone's controller sets its throttle and thrust direction, the drone
 * updates itself, and then the physics moves every body, with the ground added by
 * {@link GroundContactEngine}. The step size never changes: {@link #advance(double)} turns real
 * time into a whole number of steps, so the same scenario always gives the same result, whatever
 * the frame rate or the speed.
 *
 * <p>The engine can be paused, sped up or slowed down, and reset to the start of its scenario.
 * Views read it only through {@link #snapshot()}.
 *
 * <p>The engine does not drive the drones' lifecycle itself: it never calls {@code takeOff},
 * {@code climbComplete} or {@code land}. That is the job of the missions: each step the engine
 * runs every pilot's {@code MissionRunner}, which takes off, flies and lands its drone. A drone
 * with no mission that starts idle stays idle, and a drone only lands or crashes through ground
 * contact while it is flying or landing.
 *
 * <p>The engine owns an {@link EventBus}. Drones and missions publish to it during a step, and
 * the events reach the listeners added with {@link #subscribe(SimulationListener)} at the end of
 * that step.
 *
 * <p>Obstacle and drone-drone collisions (FR13) are not checked yet.
 */
public final class SimulationEngine {

  /** The slowest speed, in simulated seconds per real second. */
  public static final double MIN_TIME_SCALE = 0.1;

  /** The fastest speed, in simulated seconds per real second. */
  public static final double MAX_TIME_SCALE = 10;

  /** The most steps one call to {@link #advance(double)} runs, so a long pause cannot freeze it. */
  public static final int MAX_STEPS_PER_ADVANCE = 1000;

  private static final double ROUNDING_ALLOWANCE = 1e-9;

  private final Function<SimulationClock, Scenario> scenarioFactory;
  private final double dt = PhysicsConstants.TIME_STEP;
  private StepClock clock;
  private Scenario scenario;
  private PhysicsEngine physics;
  private List<Vector3D> homes;
  private boolean paused;
  private double timeScale = 1;
  private double owed;
  private final EventBus events = new EventBus();

  /**
   * Creates an engine and builds its scenario.
   *
   * @param scenarioFactory builds the scenario; it is given the engine's clock (for example for
   *     gusty wind) and is called again on every {@link #reset()}, so it must return new drones
   *     each time; {@link #reset()} throws if it does not. Forces, controllers and missions must
   *     be built inside it too: one built outside (such as a {@code GustyWind}) is shared by
   *     every run and carries its state across a reset, so the run after a reset differs
   * @throws NullPointerException if the factory is {@code null} or returns {@code null}
   */
  public SimulationEngine(Function<SimulationClock, Scenario> scenarioFactory) {
    this.scenarioFactory =
        Objects.requireNonNull(scenarioFactory, "scenarioFactory must not be null");
    build();
  }

  /**
   * Throws the world away and builds the scenario again from the start. Pause and speed stay.
   *
   * @throws IllegalStateException if the scenario factory gives back a drone from the last run
   */
  public void reset() {
    build();
  }

  /**
   * Runs one fixed step, even when paused (for stepping through a paused simulation).
   *
   * <p>Each mission runs its current step first, for parked drones too, so a mission can take
   * off. Then every active drone's controller is asked for its command, and only then are the
   * commands applied, so a controller that throws leaves every drone's motion as it was and the
   * clock does not move. It is not a full undo, though: the missions have already run, and the
   * controllers asked before the one that threw have already updated their own state (for example
   * a PID integral), so retrying the step does not give exactly the same result.
   *
   * <p>Events published during the step are delivered to the listeners at its end, and also when
   * it throws, so no event is left waiting for a later step or a reset.
   *
   * @throws NullPointerException if a controller returns no command
   */
  public void step() {
    events.setTime(clock.now());
    try {
      for (Pilot pilot : scenario.pilots()) {
        pilot.mission().ifPresent(runner -> runner.update(dt));
      }
      List<Drone> flying = new ArrayList<>();
      List<ControlCommand> commands = new ArrayList<>();
      for (Pilot pilot : scenario.pilots()) {
        Drone drone = pilot.drone();
        if (drone.isActive()) {
          flying.add(drone);
          commands.add(Objects.requireNonNull(pilot.flightController().decide(drone, dt),
              () -> "The controller of drone " + drone.getId() + " returned no command"));
        }
      }
      for (int i = 0; i < flying.size(); i++) {
        Drone drone = flying.get(i);
        drone.setThrottle(commands.get(i).throttle());
        drone.setThrustDirection(commands.get(i).direction());
        drone.update(dt);
      }
      physics.step(dt);
      clock.advance();
    } finally {
      events.deliver();
    }
  }

  /**
   * Moves the simulation on by some real time, scaled by the speed. Runs as many whole steps as
   * that time covers and keeps the part of a step left over for the next call. At most
   * {@link #MAX_STEPS_PER_ADVANCE} steps run; past that the whole backlog is dropped, so a long
   * stall does not make the simulation race to catch up. Does nothing while paused.
   *
   * @param realSeconds the real time that passed, in seconds, not negative and finite
   * @return how many steps were run
   * @throws IllegalArgumentException if the time is negative or not finite
   */
  public int advance(double realSeconds) {
    if (!Double.isFinite(realSeconds) || realSeconds < 0) {
      throw new IllegalArgumentException(
          "Real time must be finite and not negative but was " + realSeconds);
    }
    if (paused) {
      return 0;
    }
    owed += realSeconds * timeScale;
    // the small allowance keeps rounding from losing a step, so 0.1 s is always 10 steps
    long due = (long) Math.floor(owed / dt + ROUNDING_ALLOWANCE);
    int steps = (int) Math.min(due, MAX_STEPS_PER_ADVANCE);
    int done = 0;
    try {
      for (; done < steps; done++) {
        step();
      }
    } finally {
      // only the steps that ran are paid for, even if one of them threw
      if (due > MAX_STEPS_PER_ADVANCE) {
        owed = 0; // fell too far behind: drop the backlog instead of catching up in a burst
      } else {
        owed = Math.max(0, owed - done * dt);
      }
    }
    return steps;
  }

  /**
   * Adds a listener for the simulation's events, such as take-off, landing and low battery. It
   * stays subscribed across {@link #reset()}. A listener that throws does not stop the simulation.
   *
   * @param listener the listener, not {@code null}
   * @throws NullPointerException if the listener is {@code null}
   */
  public void subscribe(SimulationListener listener) {
    events.subscribe(listener);
  }

  /** Pauses the simulation: {@link #advance(double)} runs no steps until it is resumed. */
  public void pause() {
    paused = true;
  }

  /** Resumes a paused simulation. */
  public void resume() {
    paused = false;
  }

  /**
   * Tells whether the simulation is paused.
   *
   * @return {@code true} if paused
   */
  public boolean isPaused() {
    return paused;
  }

  /**
   * Sets the speed.
   *
   * @param timeScale simulated seconds per real second, from {@link #MIN_TIME_SCALE} to
   *     {@link #MAX_TIME_SCALE}
   * @throws IllegalArgumentException if the speed is out of range or not finite
   */
  public void setTimeScale(double timeScale) {
    if (!(timeScale >= MIN_TIME_SCALE && timeScale <= MAX_TIME_SCALE)) {
      throw new IllegalArgumentException("Speed must be from " + MIN_TIME_SCALE + " to "
          + MAX_TIME_SCALE + " but was " + timeScale);
    }
    this.timeScale = timeScale;
  }

  /**
   * Returns the speed.
   *
   * @return simulated seconds per real second
   */
  public double getTimeScale() {
    return timeScale;
  }

  /**
   * Returns the simulated time.
   *
   * @return seconds since the start or the last reset
   */
  public double getTime() {
    return clock.now();
  }

  /**
   * Returns the live drones, in the order the scenario lists them. This is for the engine and
   * its tests only: anything else reads the simulation through {@link #snapshot()}.
   *
   * @return an unmodifiable list of the live drones
   */
  List<Drone> getDrones() {
    return scenario.pilots().stream().map(Pilot::drone).toList();
  }

  /**
   * Takes a read-only copy of the simulation for the views.
   *
   * @return the snapshot
   */
  public WorldSnapshot snapshot() {
    List<Pilot> pilots = scenario.pilots();
    List<DroneSnapshot> drones = new ArrayList<>(pilots.size());
    for (int i = 0; i < pilots.size(); i++) {
      Pilot pilot = pilots.get(i);
      // a mission's current step picks the controller, so its target is the one to draw
      drones.add(DroneSnapshot.of(pilot.drone(), homes.get(i),
          pilot.flightController().target().orElse(null)));
    }
    return new WorldSnapshot(clock.now(), clock.getStepCount(), paused, timeScale, drones,
        scenario.obstacles());
  }

  private void build() {
    StepClock newClock = new StepClock(dt);
    Scenario newScenario = Objects.requireNonNull(scenarioFactory.apply(newClock),
        "scenarioFactory must not return null");
    if (scenario != null) {
      for (Pilot pilot : newScenario.pilots()) {
        for (Pilot old : scenario.pilots()) {
          if (pilot.drone() == old.drone()) {
            throw new IllegalStateException("The scenario factory gave back drone "
                + pilot.drone().getId() + " from the last run; it must build new drones every"
                + " time, or a reset would keep the old position, speed and state");
          }
        }
      }
    }
    PhysicsEngine newPhysics =
        new GroundContactEngine(new OwnPhysicsEngine(newScenario.forces()));
    List<Vector3D> newHomes = new ArrayList<>();
    for (Pilot pilot : newScenario.pilots()) {
      newPhysics.addBody(pilot.drone());
      pilot.drone().setEvents(events);
      pilot.mission().ifPresent(runner -> runner.setEvents(events));
      pilot.controller().reset();
      newHomes.add(pilot.drone().getPosition());
    }
    clock = newClock;
    scenario = newScenario;
    physics = newPhysics;
    homes = List.copyOf(newHomes);
    owed = 0;
  }
}
