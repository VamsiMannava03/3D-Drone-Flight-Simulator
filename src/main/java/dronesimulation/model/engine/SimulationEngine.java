package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.control.FixedWingGains;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.FixedWing;
import dronesimulation.model.events.EventBus;
import dronesimulation.model.events.SimulationListener;
import dronesimulation.model.missions.DropPayloadStep;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionFile;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionRunner;
import dronesimulation.model.missions.MissionStep;
import dronesimulation.model.missions.MissionValidator;
import dronesimulation.model.missions.NullMissionStep;
import dronesimulation.model.missions.PickUpPayloadStep;
import dronesimulation.model.missions.RouteStep;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.obstacles.ObstacleField;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.Force;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.PhysicsEngine;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StepClock;
import dronesimulation.model.physics.WindField;
import dronesimulation.model.world.CollisionDetector;
import dronesimulation.model.world.NoFlyZone;
import dronesimulation.model.world.NoFlyZoneMonitor;
import dronesimulation.model.world.ReturnHomePolicy;
import dronesimulation.model.world.ZoneDetour;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Runs the simulation in fixed steps of {@link PhysicsConstants#TIME_STEP} seconds.
 *
 * <p>Each step, every active drone's controller sets its throttle and thrust direction, the drone
 * updates itself, and then the physics moves every body, with the ground added by
 * {@link GroundContactEngine}. Then the {@link CollisionDetector} crashes every drone that
 * touches a building or another drone, as every collision is a crash, and a crashed drone in the
 * air falls under the scenario's forces until it lies on the ground or on a roof. The step size never changes: {@link #advance(double)} turns real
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
 * <p>The engine owns an {@link EventBus}. Drones, missions and the collision detector publish
 * to it during a step, and the events reach the listeners added with
 * {@link #subscribe(SimulationListener)} at the end of that step. After the collisions, a
 * {@link NoFlyZoneMonitor} reports drones entering and leaving the scenario's no-fly zones. The
 * event log
 * ({@link #getEvents()}) is one of those listeners.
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

  /**
   * How far past the furthest moment reached so far {@link #seek(double)} may go, in seconds, so
   * a mistyped time cannot freeze the caller while millions of steps run.
   */
  public static final double MAX_SEEK_AHEAD = 60;

  private static final double ROUNDING_ALLOWANCE = 1e-9;

  private final Function<SimulationClock, Scenario> scenarioFactory;
  private final double dt = PhysicsConstants.TIME_STEP;
  private StepClock clock;
  private Scenario scenario;
  private PhysicsEngine physics;
  private List<Vector3D> homes;
  private FlightRecorder recorder;
  private CollisionDetector collisions;
  private NoFlyZoneMonitor zones;
  /** Sends drones home on low battery, if the scenario asks for it; otherwise {@code null}. */
  private ReturnHomePolicy returnHome;
  private List<Pilot> pilots;
  private final List<Order> orders = new ArrayList<>();
  private boolean paused;
  private double timeScale = 1;
  private double owed;
  private long furthestStep;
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
   * Throws the world away and builds the scenario again from the start, without the orders given
   * with {@link #flyTo(String, Vector3D)} and {@link #flyMission(String, MissionPlan)}. Pause and
   * speed stay.
   *
   * @throws IllegalStateException if the scenario factory gives back a drone from the last run
   */
  public void reset() {
    build();
    orders.clear(); // only once the new run exists, so a failed reset keeps the orders
    furthestStep = 0;
  }

  /**
   * Sends a flying drone to a point: from now on it flies there and holds it, with the controller
   * a mission's {@link GoToStep} uses: a {@link WaypointController} for a multirotor, and for a
   * plane a {@link dronesimulation.model.control.FixedWingController} that circles the point and
   * knows the wind of the scenario's {@link AtmosphericDrag}. The order is kept with the step it
   * was given at, so {@link #seek(double)} gives it again at the same moment and the run stays
   * the same.
   *
   * <p>A drone flying a mission takes the point as a detour: it flies there first, then picks its
   * mission up again at the step it was on (see {@link MissionRunner#detour}), so the user can
   * push it off course and watch it find its way back. A take-off it was making is ended and the
   * drone counts as flying. A drone whose mission has ended just flies to the point and holds it.
   * A multirotor whose straight way there crosses a no-fly zone below its ceiling flies round it
   * instead, the shorter way (see {@link ZoneDetour}). A plane circles no lower than the height it climbs
   * to after a launch ({@link FixedWingGains#launchHeight()}, 15 m by default), so a lower point
   * is raised to it. A drone that is landing does not take the order: a drone cannot go from
   * landing back to flying.
   *
   * @param droneId the drone
   * @param point where to fly, at least {@link #MIN_ORDER_ALTITUDE} metres up and clear of every
   *     building, so the drone fits there
   * @return {@code true} if the drone took the order, {@code false} if it is not flying, or is
   *     landing
   * @throws NullPointerException if the id or the point is {@code null}
   * @throws IllegalArgumentException if no drone has that id, or the point is too low, inside or
   *     touching a building, or inside a no-fly zone
   */
  public boolean flyTo(String droneId, Vector3D point) {
    Objects.requireNonNull(droneId, "droneId must not be null");
    Objects.requireNonNull(point, "point must not be null");
    if (point.z() < MIN_ORDER_ALTITUDE) {
      throw new IllegalArgumentException("A drone can only be sent at least "
          + MIN_ORDER_ALTITUDE + " m up, not " + point.z() + " m");
    }
    int index = indexOf(droneId);
    Drone drone = pilots.get(index).drone();
    boolean plane = drone.getWing().hasLift();
    // a plane circles no lower than it climbs to after a launch, as when its mission is aborted
    Vector3D goal = plane ? new Vector3D(point.x(), point.y(),
        Math.max(point.z(), FixedWingGains.DEFAULT.launchHeight())) : point;
    for (Obstacle obstacle : scenario.obstacles()) {
      if (obstacle.collidesWith(goal, drone.getRadius())) {
        throw new IllegalArgumentException("A drone cannot be sent into " + obstacle.getId());
      }
    }
    ZoneDetour.zoneAt(goal, scenario.zones()).ifPresent(zone -> {
      throw new IllegalArgumentException(
          "A drone cannot be sent into the " + zone.id() + " no-fly zone");
    });
    if (!drone.isActive() || "LANDING".equals(drone.getState().name())) {
      return false;
    }
    order(new Order(clock.getStepCount(), index, goal, null));
    return true;
  }

  /**
   * Checks a mission against a drone as it is now, without flying it (FR11).
   *
   * @param droneId the drone
   * @param plan the mission
   * @return the steps the drone cannot fly, in order; empty if it can fly them all
   * @throws NullPointerException if the id or the plan is {@code null}
   * @throws IllegalArgumentException if no drone has that id
   */
  public List<MissionValidator.Problem> checkMission(String droneId, MissionPlan plan) {
    Objects.requireNonNull(droneId, "droneId must not be null");
    Objects.requireNonNull(plan, "plan must not be null");
    List<MissionValidator.Problem> problems = new ArrayList<>(
        MissionValidator.validate(plan, pilots.get(indexOf(droneId)).drone()));
    problems.addAll(zoneProblems(plan));
    problems.sort(Comparator.comparingInt(MissionValidator.Problem::index));
    return List.copyOf(problems);
  }

  /**
   * Gives a drone a mission to fly from now on, as the user asked: a parked drone starts with a
   * take-off, a flying one carries on from where it is. A mission it was flying is aborted, and
   * plane steps get the scenario's wind. Like {@link #flyTo(String, Vector3D)}, the order is kept
   * with the step it was given at, so {@link #seek(double)} gives it again at the same moment.
   *
   * @param droneId the drone
   * @param plan the mission
   * @throws NullPointerException if the id or the plan is {@code null}
   * @throws IllegalArgumentException if no drone has that id, or the drone cannot fly the
   *     mission; the message names the first step it cannot fly
   */
  public void flyMission(String droneId, MissionPlan plan) {
    List<MissionValidator.Problem> problems = checkMission(droneId, plan);
    if (!problems.isEmpty()) {
      MissionValidator.Problem first = problems.get(0);
      throw new IllegalArgumentException(
          "Step " + (first.index() + 1) + " cannot be flown: " + first.message());
    }
    order(new Order(clock.getStepCount(), indexOf(droneId), null, plan));
  }

  private void order(Order order) {
    long now = order.step();
    orders.removeIf(later -> later.step() > now); // after a seek back, a new order starts anew
    orders.add(order);
    give(order);
  }

  /**
   * Goes to a moment of the run. Going back builds the scenario again and runs it up to that
   * time, giving the orders again at the steps they were first given at, so it is the same run;
   * going ahead carries on from now. Orders given
   * after that time are kept and given again if the run gets there, unless a new order is given
   * first. Pause and speed stay. Going back replays the events up to that time, so listeners
   * hear them again, as after a {@link #reset()}.
   *
   * @param time the simulated time to go to, in seconds, not negative and finite; it is rounded
   *     to a whole step, and at most {@link #MAX_SEEK_AHEAD} past the furthest time reached
   * @throws IllegalArgumentException if the time is negative, not finite or too far ahead
   */
  public void seek(double time) {
    if (!Double.isFinite(time) || time < 0) {
      throw new IllegalArgumentException("time must be finite and not negative but was " + time);
    }
    long target = Math.round(time / dt);
    long limit = Math.max(furthestStep, clock.getStepCount()) + Math.round(MAX_SEEK_AHEAD / dt);
    if (target > limit) {
      throw new IllegalArgumentException(String.format(Locale.ROOT,
          "Can only seek up to %.2f s, %.0f s past the furthest point reached, not %s s",
          limit * dt, MAX_SEEK_AHEAD, time));
    }
    if (target < clock.getStepCount()) {
      build(); // going back: run it again from the start; going ahead just carries on
      giveOrdersFor(0);
    }
    while (clock.getStepCount() < target) {
      step();
    }
  }

  private void give(Order order) {
    Pilot pilot = pilots.get(order.pilot());
    Drone drone = pilot.drone();
    MissionStep way = order.plan() == null ? wayTo(drone, drone.getPosition(), order.point())
        : null;
    String where = order.plan() == null ? String.format(Locale.ROOT, "to (%.0f, %.0f, %.0f)",
        order.point().x(), order.point().y(), order.point().z())
        + (way instanceof RouteStep route ? " round the " + route.getAround() + " no-fly zone"
            : "") : "";
    // a point is a detour for a drone on a mission: it flies there, then back to its mission
    if (order.plan() == null && pilot.mission()
        .filter(runner -> runner.detour(way, rest -> roundTheZones(drone, rest))).isPresent()) {
      recorder.add(new FlightEvent(clock.now(), drone.getId(), FlightEvent.Kind.ORDERED,
          where + ", then back to its mission"));
      return;
    }
    pilot.mission().ifPresent(runner -> runner.abort()); // the user takes over from the mission
    String what;
    if (order.plan() == null) {
      way.start(drone, air()); // a waypoint controller, a way round a zone, or a plane's circle
      pilots.set(order.pilot(), new Pilot(drone, way.controller()));
      if (returnHome != null) {
        returnHome.unwatch(drone.getId()); // its mission is over: nothing to send home
      }
      what = where;
    } else {
      Pilot onMission = Pilot.onMission(drone, roundTheZones(drone, order.plan()), air());
      onMission.mission().orElseThrow().setEvents(events);
      pilots.set(order.pilot(), onMission);
      watch(onMission, homes.get(order.pilot()));
      int steps = order.plan().steps().size();
      what = "on a mission of " + steps + (steps == 1 ? " step" : " steps");
    }
    recorder.add(new FlightEvent(clock.now(), drone.getId(), FlightEvent.Kind.ORDERED, what));
  }

  /** The air the scenario's drag blows with, for plane steps; calm air if it has no drag. */
  private AirData air() {
    for (Force force : scenario.forces()) {
      if (force instanceof AtmosphericDrag drag) {
        return new AirData(drag.getAtmosphere(), drag.getWind());
      }
    }
    return AirData.CALM;
  }

  private void giveOrdersFor(long stepCount) {
    for (Order order : ordersFor(stepCount)) {
      give(order);
    }
  }

  private List<Order> ordersFor(long stepCount) {
    if (orders.isEmpty() || orders.get(orders.size() - 1).step() < stepCount) {
      return List.of(); // the usual case: no order waits to be given again
    }
    List<Order> due = new ArrayList<>();
    for (Order order : orders) {
      if (order.step() == stepCount) {
        due.add(order);
      }
    }
    return due;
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
    List<Order> due;
    try {
      for (Pilot pilot : pilots) {
        pilot.mission().ifPresent(runner -> runner.update(dt));
      }
      List<Drone> flying = new ArrayList<>();
      List<ControlCommand> commands = new ArrayList<>();
      for (Pilot pilot : pilots) {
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
      fallWrecks();
      clock.advance();
      furthestStep = Math.max(furthestStep, clock.getStepCount());
      stopCrashed(collisions.check(getDrones()));
      zones.check(getDrones());
      recorder.afterStep(clock.now(), events.getTime(), pilots);
      // orders to give again after a seek(), taken before the events go out: an order a
      // listener gives while hearing them is given once, by order(), and not again here
      due = ordersFor(clock.getStepCount());
    } finally {
      events.deliver();
    }
    // Replaying a run after seek(): orders come after the step's events, as they did when the
    // user gave them between two steps, so the log reads the same.
    for (Order order : due) {
      if (orders.contains(order)) { // unless a listener's new order replaced it
        give(order);
      }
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
    return pilots.stream().map(Pilot::drone).toList();
  }

  /**
   * Takes a read-only copy of the simulation for the views.
   *
   * @return the snapshot
   */
  public WorldSnapshot snapshot() {
    List<DroneSnapshot> drones = new ArrayList<>(pilots.size());
    WindField wind = air().wind();
    for (int i = 0; i < pilots.size(); i++) {
      Pilot pilot = pilots.get(i);
      // a mission's current step picks the controller, so its target is the one to draw
      String step = pilot.mission().map(runner -> describe(runner.getCurrentStep())).orElse("");
      drones.add(DroneSnapshot.of(pilot.drone(), homes.get(i),
          pilot.flightController().target().orElse(null), step,
          wind.airVelocityAt(pilot.drone().getPosition())));
    }
    return new WorldSnapshot(clock.now(), clock.getStepCount(), paused, timeScale, drones,
        scenario.obstacles(), recorder.events(), scenario.zones(),
        wind.airVelocityAt(new Vector3D(0, 0, WorldSnapshot.WIND_HEIGHT)),
        recorder.parcels());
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

  /** A drone that has just crashed into something stops dead where it hit and only falls. */
  private void stopCrashed(List<String> crashed) {
    for (String id : crashed) {
      Drone drone = pilots.get(indexOf(id)).drone();
      drone.setVelocity(new Vector3D(0, 0, Math.min(0, drone.getVelocity().z())));
    }
  }

  /**
   * Moves crashed drones that are still in the air under the scenario's forces (gravity, and
   * drag and wind if the scenario has them), with the same semi-implicit Euler step as the
   * physics, until they lie on the ground or on a roof. A wreck blown against a wall slides
   * down it instead of stopping there. The physics leaves crashed drones alone,
   * since it assumes a drone only crashes on the ground.
   */
  private void fallWrecks() {
    for (Drone drone : getDrones()) {
      if (!drone.isCrashed() || drone.getPosition().z() <= 0) {
        continue;
      }
      Vector3D force = Vector3D.ZERO;
      for (Force each : scenario.forces()) {
        force = force.add(each.compute(drone));
      }
      Vector3D velocity = drone.getVelocity().add(force.scale(dt / drone.getMass()));
      Vector3D position = drone.getPosition().add(velocity.scale(dt));
      if (insideAnObstacle(position)) {
        // against a wall: drop the sideways part and keep falling; on a roof: stop there
        velocity = new Vector3D(0, 0, velocity.z());
        position = new Vector3D(drone.getPosition().x(), drone.getPosition().y(), position.z());
        if (insideAnObstacle(position)) {
          drone.setVelocity(Vector3D.ZERO); // it lies on the roof it fell onto
          continue;
        }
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

  /**
   * An order from {@link #flyTo(String, Vector3D)} or {@link #flyMission(String, MissionPlan)}:
   * the step it was given at, whom, and either where ({@code plan} is {@code null}) or what.
   */
  private record Order(long step, int pilot, Vector3D point, MissionPlan plan) {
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
    pilots = new ArrayList<>(newScenario.pilots());
    ObstacleField field = new ObstacleField();
    newScenario.obstacles().forEach(field::add);
    collisions = new CollisionDetector(field, events);
    zones = new NoFlyZoneMonitor(newScenario.zones(), events);
    if (recorder != null) {
      events.unsubscribe(recorder);
    }
    recorder = new FlightRecorder(pilots);
    events.subscribe(recorder);
    if (returnHome != null) {
      events.unsubscribe(returnHome);
      returnHome = null;
    }
    if (newScenario.returnHomeHeight() > 0) {
      returnHome = new ReturnHomePolicy(events, newScenario.returnHomeHeight());
      events.subscribe(returnHome);
      for (int i = 0; i < pilots.size(); i++) {
        watch(pilots.get(i), homes.get(i));
      }
    }
    owed = 0;
  }

  /**
   * Describes a mission step for people: as a mission file writes it, such as
   * {@code "goto 10.0 5.0 15.0"}, or from its class name for a step a file cannot hold, such as
   * {@code "fly home"} for the return-home policy's step.
   */
  /**
   * The step that flies a drone from one point to another: straight there, or for a multirotor
   * whose straight way crosses a no-fly zone, round it.
   */
  private MissionStep wayTo(Drone drone, Vector3D from, Vector3D to) {
    if (drone.getWing().hasLift()) {
      return new GoToStep(to); // a plane circles its point and cannot thread past corners
    }
    List<Vector3D> points = ZoneDetour.route(from, to, scenario.zones());
    if (points.size() == 1) {
      return new GoToStep(to);
    }
    String around = ZoneDetour.firstCrossed(from, to, scenario.zones())
        .map(NoFlyZone::id).orElse("zone");
    return new RouteStep(points, around);
  }

  /**
   * A mission with every go-to step whose straight way crosses a no-fly zone replaced by the way
   * round it, worked out from where the drone will be when the step starts. A way round already
   * in the mission is worked out again from there, since it may have been planned from elsewhere.
   */
  private MissionPlan roundTheZones(Drone drone, MissionPlan plan) {
    List<MissionStep> steps = new ArrayList<>();
    Vector3D at = drone.getPosition();
    boolean changed = false;
    for (MissionStep step : plan.steps()) {
      if (step instanceof GoToStep go) {
        MissionStep way = wayTo(drone, at, go.getTarget());
        changed |= way instanceof RouteStep;
        steps.add(way instanceof RouteStep ? way : step);
        at = go.getTarget();
      } else if (step instanceof RouteStep route) {
        // a way round worked out from somewhere else, as after a detour: worked out again
        steps.add(wayTo(drone, at, route.getTarget()));
        changed = true;
        at = route.getTarget();
      } else {
        steps.add(step);
        if (step instanceof TakeOffStep takeOff) {
          at = new Vector3D(at.x(), at.y(), takeOff.getAltitude());
        } else if (step instanceof LandStep) {
          at = new Vector3D(at.x(), at.y(), 0);
        }
      }
    }
    return changed ? new MissionPlan(steps) : plan;
  }

  /** The mission steps that would end inside a no-fly zone, as problems to show the user. */
  private List<MissionValidator.Problem> zoneProblems(MissionPlan plan) {
    List<MissionValidator.Problem> problems = new ArrayList<>();
    for (int i = 0; i < plan.steps().size(); i++) {
      if (plan.steps().get(i) instanceof GoToStep go) {
        int index = i;
        ZoneDetour.zoneAt(go.getTarget(), scenario.zones()).ifPresent(zone -> problems.add(
            new MissionValidator.Problem(index, "the point is inside the " + zone.id()
                + " no-fly zone")));
      }
    }
    return problems;
  }

  static String describe(MissionStep step) {
    if (step instanceof NullMissionStep) {
      return ""; // the mission has ended
    }
    if (step instanceof RouteStep route) {
      Vector3D t = route.getTarget();
      return String.format(Locale.ROOT, "goto %.1f %.1f %.1f round the %s", t.x(), t.y(), t.z(),
          route.getAround());
    }
    if (step instanceof TakeOffStep || step instanceof GoToStep || step instanceof HoverStep
        || step instanceof DropPayloadStep || step instanceof LandStep
        || step instanceof PickUpPayloadStep) {
      return MissionFile.format(new MissionPlan(List.of(step))).strip();
    }
    String name = step.getClass().getSimpleName().replaceFirst("Step$", "");
    return name.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
  }

  /**
   * Has the return-home policy watch a drone on a mission, if the scenario asks for it. Drones
   * that started in the air have no pad to go back to, and planes cannot fly the trip home.
   */
  private void watch(Pilot pilot, Vector3D home) {
    if (returnHome == null || pilot.drone() instanceof FixedWing || home.z() != 0) {
      return;
    }
    Optional<MissionRunner> runner = pilot.mission();
    if (runner.isPresent()) {
      returnHome.watch(pilot.drone(), runner.get(), home);
    }
  }
}
