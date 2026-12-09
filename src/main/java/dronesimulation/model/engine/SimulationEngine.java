package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.PhysicsEngine;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StepClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * Runs the simulation in fixed steps of {@link PhysicsConstants#TIME_STEP} seconds.
 *
 * <p>Each step, every active drone's controller sets its throttle and thrust direction, the drone
 * updates itself, and then the physics moves every body, with the ground added by
 * {@link GroundContactEngine}. A drone that then touches a building or another flying drone
 * crashes, as every collision is a crash, and a crashed drone in the air falls until it lies on
 * the ground or on a roof. The step size never changes: {@link #advance(double)} turns real
 * time into a whole number of steps, so the same scenario always gives the same result, whatever
 * the frame rate or the speed.
 *
 * <p>The engine can be paused, sped up or slowed down, and reset to the start of its scenario.
 * Views read it only through {@link #snapshot()}.
 *
 * <p>The engine does not drive the drones' lifecycle: it never calls {@code takeOff},
 * {@code climbComplete} or {@code land}. That is the job of the missions, through
 * {@code MissionRunner}. Until a mission does it, an idle drone stays idle, and a drone only
 * lands or crashes through ground contact while it is flying or landing.
 */
public final class SimulationEngine {

  /** The slowest speed, in simulated seconds per real second. */
  public static final double MIN_TIME_SCALE = 0.1;

  /** The fastest speed, in simulated seconds per real second. */
  public static final double MAX_TIME_SCALE = 10;

  /** The most steps one call to {@link #advance(double)} runs, so a long pause cannot freeze it. */
  public static final int MAX_STEPS_PER_ADVANCE = 1000;

  /** The lowest point a drone can be sent to, in metres, so it is not flown into the ground. */
  public static final double MIN_ORDER_ALTITUDE = 2;

  private static final double ROUNDING_ALLOWANCE = 1e-9;

  private final Function<SimulationClock, Scenario> scenarioFactory;
  private final double dt = PhysicsConstants.TIME_STEP;
  private StepClock clock;
  private Scenario scenario;
  private PhysicsEngine physics;
  private List<Vector3D> homes;
  private FlightRecorder recorder;
  private List<Pilot> pilots;
  private final List<FlyTo> orders = new ArrayList<>();
  private boolean paused;
  private double timeScale = 1;
  private double owed;

  /**
   * Creates an engine and builds its scenario.
   *
   * @param scenarioFactory builds the scenario; it is given the engine's clock (for example for
   *     gusty wind) and is called again on every {@link #reset()}, so it must return new drones
   *     each time; {@link #reset()} throws if it does not
   * @throws NullPointerException if the factory is {@code null} or returns {@code null}
   */
  public SimulationEngine(Function<SimulationClock, Scenario> scenarioFactory) {
    this.scenarioFactory =
        Objects.requireNonNull(scenarioFactory, "scenarioFactory must not be null");
    build();
  }

  /**
   * Throws the world away and builds the scenario again from the start, without the orders given
   * with {@link #flyTo(String, Vector3D)}. Pause and speed stay.
   *
   * @throws IllegalStateException if the scenario factory gives back a drone from the last run
   */
  public void reset() {
    orders.clear();
    build();
  }

  /**
   * Sends a flying drone to a point: from now on a {@link WaypointController} flies it there and
   * holds it. The order is kept with the step it was given at, so {@link #seek(double)} gives it
   * again at the same moment and the run stays the same.
   *
   * @param droneId the drone
   * @param point where to fly, at least {@link #MIN_ORDER_ALTITUDE} metres up
   * @return {@code true} if the drone took the order, {@code false} if it is not flying
   * @throws NullPointerException if the id or the point is {@code null}
   * @throws IllegalArgumentException if no drone has that id or the point is too low
   */
  public boolean flyTo(String droneId, Vector3D point) {
    Objects.requireNonNull(droneId, "droneId must not be null");
    Objects.requireNonNull(point, "point must not be null");
    if (point.z() < MIN_ORDER_ALTITUDE) {
      throw new IllegalArgumentException("A drone can only be sent at least "
          + MIN_ORDER_ALTITUDE + " m up, not " + point.z() + " m");
    }
    int index = indexOf(droneId);
    if (!pilots.get(index).drone().isActive()) {
      return false;
    }
    long now = clock.getStepCount();
    orders.removeIf(later -> later.step() > now); // after a seek back, a new order starts anew
    FlyTo order = new FlyTo(now, index, point);
    orders.add(order);
    give(order);
    return true;
  }

  /**
   * Goes to a moment of the run. Going back builds the scenario again and runs it up to that
   * time, giving the orders again at the steps they were first given at, so it is the same run;
   * going ahead carries on from now. Orders given
   * after that time are kept and given again if the run gets there, unless a new order is given
   * first. Pause and speed stay.
   *
   * @param time the simulated time to go to, in seconds, not negative and finite; it is rounded
   *     to a whole step
   * @throws IllegalArgumentException if the time is negative or not finite
   */
  public void seek(double time) {
    if (!Double.isFinite(time) || time < 0) {
      throw new IllegalArgumentException("time must be finite and not negative but was " + time);
    }
    long target = Math.round(time / dt);
    if (target < clock.getStepCount()) {
      build(); // going back: run it again from the start; going ahead just carries on
      giveOrdersFor(0);
    }
    while (clock.getStepCount() < target) {
      step();
    }
  }

  private void give(FlyTo order) {
    Pilot pilot = pilots.get(order.pilot());
    pilots.set(order.pilot(), new Pilot(pilot.drone(), new WaypointController(order.point())));
    recorder.add(new FlightEvent(clock.now(), pilot.drone().getId(), FlightEvent.Kind.ORDERED,
        String.format(Locale.ROOT, "to (%.0f, %.0f, %.0f)", order.point().x(),
            order.point().y(), order.point().z())));
  }

  private void giveOrdersFor(long stepCount) {
    for (FlyTo order : orders) {
      if (order.step() == stepCount) {
        give(order);
      }
    }
  }

  private int indexOf(String droneId) {
    for (int i = 0; i < pilots.size(); i++) {
      if (pilots.get(i).drone().getId().equals(droneId)) {
        return i;
      }
    }
    throw new IllegalArgumentException("No drone has the id " + droneId);
  }

  /**
   * Runs one fixed step, even when paused (for stepping through a paused simulation).
   *
   * <p>Every active drone's controller is asked for its command first, and only then are the
   * commands applied, so a controller that throws leaves every drone as it was and the step does
   * not happen.
   *
   * @throws NullPointerException if a controller returns no command
   */
  public void step() {
    List<Drone> flying = new ArrayList<>();
    List<ControlCommand> commands = new ArrayList<>();
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      if (drone.isActive()) {
        flying.add(drone);
        commands.add(Objects.requireNonNull(pilot.controller().decide(drone, dt),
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
    fallWrecks();
    clock.advance();
    findCollisions();
    recorder.afterStep(clock.now(), pilots);
    if (!orders.isEmpty() && orders.get(orders.size() - 1).step() >= clock.getStepCount()) {
      giveOrdersFor(clock.getStepCount()); // replaying a run after seek()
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
      if (due > MAX_STEPS_PER_ADVANCE && done == steps) {
        owed = 0; // fell too far behind: drop the backlog instead of catching up in a burst
      } else {
        owed = Math.max(0, owed - done * dt);
      }
    }
    return steps;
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
    return pilots.stream().map(Pilot::drone).toList();
  }

  /**
   * Takes a read-only copy of the simulation for the views.
   *
   * @return the snapshot
   */
  public WorldSnapshot snapshot() {
    List<DroneSnapshot> drones = new ArrayList<>(pilots.size());
    for (int i = 0; i < pilots.size(); i++) {
      Pilot pilot = pilots.get(i);
      drones.add(DroneSnapshot.of(pilot.drone(), homes.get(i), targetOf(pilot.controller())));
    }
    return new WorldSnapshot(clock.now(), clock.getStepCount(), paused, timeScale, drones,
        scenario.obstacles(), recorder.events());
  }

  /**
   * Returns what has happened to the drones so far: take-offs, landings, crashes, collisions
   * and targets reached.
   *
   * @return the events, oldest first, unmodifiable
   */
  public List<FlightEvent> getEvents() {
    return recorder.events();
  }

  /**
   * Reports how every drone's flight has gone so far, for the outcome card.
   *
   * @return the report
   */
  public FlightReport report() {
    return recorder.report(clock.now(), pilots);
  }

  /** The point a controller flies to, for drawing, or {@code null} if it has none. */
  static Vector3D targetOf(FlightController controller) {
    if (controller instanceof HoverController hover) {
      return hover.getTarget();
    }
    if (controller instanceof WaypointController waypoint) {
      return waypoint.getTarget();
    }
    return null;
  }

  /**
   * Crashes every active drone that touches a building or another active drone. Drones are
   * checked in the scenario's order, buildings first, so the result is always the same.
   */
  private void findCollisions() {
    List<Drone> drones = getDrones();
    List<Drone> crashing = new ArrayList<>();
    for (int i = 0; i < drones.size(); i++) {
      Drone drone = drones.get(i);
      if (!drone.isActive() || crashing.contains(drone)) {
        continue;
      }
      for (Obstacle obstacle : scenario.obstacles()) {
        if (obstacle.collidesWith(drone.getPosition(), drone.getRadius())) {
          collide(drone, "hit " + obstacle.getId(), crashing);
          break;
        }
      }
      for (int j = i + 1; j < drones.size() && !crashing.contains(drone); j++) {
        Drone other = drones.get(j);
        double reach = drone.getRadius() + other.getRadius();
        if (other.isActive() && !crashing.contains(other)
            && drone.getPosition().subtract(other.getPosition()).magnitude() < reach) {
          collide(drone, "hit " + other.getId(), crashing);
          collide(other, "hit " + drone.getId(), crashing);
        }
      }
    }
    for (Drone drone : crashing) {
      drone.crash();
      // it stops dead where it hit and only falls from here
      drone.setVelocity(new Vector3D(0, 0, Math.min(0, drone.getVelocity().z())));
    }
  }

  private void collide(Drone drone, String cause, List<Drone> crashing) {
    recorder.add(new FlightEvent(clock.now(), drone.getId(), FlightEvent.Kind.COLLISION, cause));
    recorder.crashCause(drone.getId(), cause);
    crashing.add(drone);
  }

  /**
   * Lets crashed drones that are still in the air fall straight down under gravity, with the same
   * semi-implicit Euler step as the physics, until they lie on the ground.
   */
  private void fallWrecks() {
    for (Drone drone : getDrones()) {
      if (!"CRASHED".equals(drone.getState().name()) || drone.getPosition().z() <= 0) {
        continue;
      }
      Vector3D velocity =
          drone.getVelocity().add(new Vector3D(0, 0, -PhysicsConstants.GRAVITY * dt));
      Vector3D position = drone.getPosition().add(velocity.scale(dt));
      if (insideAnObstacle(position)) {
        drone.setVelocity(Vector3D.ZERO); // it lies on the roof it fell onto
        continue;
      }
      if (position.z() <= 0) {
        position = new Vector3D(position.x(), position.y(), 0);
        velocity = Vector3D.ZERO;
      }
      drone.setVelocity(velocity);
      drone.setPosition(position);
    }
  }

  private boolean insideAnObstacle(Vector3D point) {
    for (Obstacle obstacle : scenario.obstacles()) {
      if (obstacle.contains(point)) {
        return true;
      }
    }
    return false;
  }

  /** An order from {@link #flyTo(String, Vector3D)}: the step it was given at, whom, where. */
  private record FlyTo(long step, int pilot, Vector3D point) {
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
      pilot.controller().reset();
      newHomes.add(pilot.drone().getPosition());
    }
    clock = newClock;
    scenario = newScenario;
    physics = newPhysics;
    homes = List.copyOf(newHomes);
    pilots = new ArrayList<>(newScenario.pilots());
    recorder = new FlightRecorder(pilots);
    owed = 0;
  }
}
