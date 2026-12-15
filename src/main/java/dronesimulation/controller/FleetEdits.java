package dronesimulation.controller;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.Pilot;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.SimulationClock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * The drones the user added to a demonstration or took away from it (the control panel's add and
 * remove drones). It is immutable: each change gives a new set of edits.
 *
 * <p>The edits decorate a scenario factory (Decorator pattern): the decorated factory builds the
 * demonstration's scenario, leaves out the removed drones and adds a fresh, parked drone for each
 * added one. A run therefore starts again from the beginning when the drones change, like it does
 * when the wind changes, and the same edits always give the same run.
 */
public final class FleetEdits {

  /** No drones added or removed. */
  public static final FleetEdits NONE = new FleetEdits(List.of(), Set.of());

  /** How far from the town centre a drone may be added, in m along x and along y. */
  public static final double MAX_DISTANCE = 150;

  /** The heaviest payload a drone may be given, in kg. */
  public static final double MAX_PAYLOAD = 5;

  /** The heaviest drone that may be added, without payload, in kg. */
  public static final double MAX_MASS = 20;

  /** The most thrust a drone that may be added can have, in N. */
  public static final double MAX_THRUST = 400;

  /** The biggest battery a drone that may be added can have, in Wh. */
  public static final double MAX_BATTERY = 500;

  /** The drone types the user can add: the multirotors, which take off from where they stand. */
  public static final List<DroneType> TYPES = List.of(DroneType.QUADCOPTER, DroneType.HEXACOPTER);

  /** The space kept between a new drone and other drones or buildings, in m. */
  private static final double CLEARANCE = 1;

  /**
   * A drone the user added, parked on the ground until it is given a mission.
   *
   * @param type the kind of drone, one of {@link #TYPES}
   * @param id its id
   * @param x where it stands, along x in m
   * @param y where it stands, along y in m
   * @param payload the payload it carries, in kg, or 0 for none
   * @param mass its own mass without the payload, in kg
   * @param maxThrust the most thrust its motors make, in N
   * @param battery its battery's capacity, in Wh
   */
  public record Added(DroneType type, String id, double x, double y, double payload,
      double mass, double maxThrust, double battery) {

    /**
     * Checks the values.
     *
     * @throws NullPointerException if the type or id is {@code null}
     * @throws IllegalArgumentException if a value is out of range; the message says which
     */
    public Added {
      Objects.requireNonNull(type, "type must not be null");
      Objects.requireNonNull(id, "id must not be null");
      if (!TYPES.contains(type)) {
        throw new IllegalArgumentException("Only " + TYPES + " can be added, not " + type);
      }
      if (id.isBlank() || !id.matches("[A-Za-z0-9_-]+")) {
        throw new IllegalArgumentException("A drone id is letters, digits, - and _, not \""
            + id + "\"");
      }
      if (!(Math.abs(x) <= MAX_DISTANCE && Math.abs(y) <= MAX_DISTANCE)) {
        throw new IllegalArgumentException(String.format(Locale.ROOT,
            "Put the drone within %.0f m of the town centre, not at (%s, %s)", MAX_DISTANCE, x,
            y));
      }
      if (!(payload >= 0 && payload <= MAX_PAYLOAD)) {
        throw new IllegalArgumentException(String.format(Locale.ROOT,
            "A payload is from 0 to %.0f kg, not %s", MAX_PAYLOAD, payload));
      }
      if (!(mass > 0 && mass <= MAX_MASS)) {
        throw new IllegalArgumentException(String.format(Locale.ROOT,
            "A drone's mass is more than 0 and at most %.0f kg, not %s", MAX_MASS, mass));
      }
      if (!(maxThrust > 0 && maxThrust <= MAX_THRUST)) {
        throw new IllegalArgumentException(String.format(Locale.ROOT,
            "Max thrust is more than 0 and at most %.0f N, not %s", MAX_THRUST, maxThrust));
      }
      if (!(battery > 0 && battery <= MAX_BATTERY)) {
        throw new IllegalArgumentException(String.format(Locale.ROOT,
            "A battery holds more than 0 and at most %.0f Wh, not %s", MAX_BATTERY, battery));
      }
      double weight = (mass + payload) * PhysicsConstants.GRAVITY;
      if (weight >= maxThrust) {
        throw new IllegalArgumentException(String.format(Locale.ROOT,
            "Too heavy to fly: %.2f kg weighs %.1f N, more than its %.1f N of thrust",
            mass + payload, weight, maxThrust));
      }
    }

    /**
     * A drone with its type's mass, thrust and battery.
     *
     * @param type the kind of drone, one of {@link #TYPES}
     * @param id its id
     * @param x where it stands, along x in m
     * @param y where it stands, along y in m
     * @param payload the payload it carries, in kg, or 0 for none
     * @throws NullPointerException if the type or id is {@code null}
     * @throws IllegalArgumentException if a value is out of range
     */
    public Added(DroneType type, String id, double x, double y, double payload) {
      this(type, id, x, y, payload, Objects.requireNonNull(type, "type must not be null").mass(),
          type.maxThrust(), type.batteryCapacity());
    }

    /**
     * Returns this drone with another id and everything else the same.
     *
     * @param newId the id
     * @return the renamed drone
     * @throws IllegalArgumentException if the id is not valid
     */
    public Added withId(String newId) {
      return new Added(type, newId, x, y, payload, mass, maxThrust, battery);
    }

        /** Builds the drone, parked where it stands. */
    Drone build() {
      Drone drone = new DroneBuilder(type, id).position(new Vector3D(x, y, 0)).mass(mass)
          .maxThrust(maxThrust).battery(battery, type.fullThrottlePower()).build();
      if (payload > 0) {
        drone.attachPayload(new Payload(payload));
      }
      return drone;
    }
  }

  private final List<Added> added;
  private final Set<String> removed;

  private FleetEdits(List<Added> added, Set<String> removed) {
    this.added = List.copyOf(added);
    this.removed = Set.copyOf(removed);
  }

  /**
   * Returns the drones added, in the order they were added.
   *
   * @return the added drones
   */
  public List<Added> added() {
    return added;
  }

  /**
   * Returns the ids of the demonstration's drones that were taken away.
   *
   * @return the removed ids
   */
  public Set<String> removed() {
    return removed;
  }

  /**
   * Returns the first free id for a new drone, such as {@code u1}.
   *
   * @param now the run as it is, for the ids in use
   * @return an id no drone has
   */
  public String nextId(WorldSnapshot now) {
    Set<String> taken = new LinkedHashSet<>();
    now.drones().forEach(d -> taken.add(d.id()));
    added.forEach(a -> taken.add(a.id()));
    for (int n = 1; ; n++) {
      if (!taken.contains("u" + n)) {
        return "u" + n;
      }
    }
  }

  /**
   * Says why a drone cannot be added where it was asked for, or nothing if it can.
   *
   * @param drone the drone to add
   * @param now the run as it is, for the buildings and the other drones' pads
   * @return the reason, or an empty string if it can be added
   */
  public String problem(Added drone, WorldSnapshot now) {
    Vector3D pad = new Vector3D(drone.x(), drone.y(), 0);
    double radius = drone.type().radius();
    for (DroneSnapshot other : now.drones()) {
      if (other.id().equals(drone.id())) {
        return "There is already a drone called " + drone.id();
      }
      double apart = Math.hypot(other.home().x() - pad.x(), other.home().y() - pad.y());
      if (apart < radius + other.radius() + CLEARANCE) {
        return "Too close to " + other.id() + "'s pad: leave a little room";
      }
    }
    for (Obstacle obstacle : now.obstacles()) {
      if (obstacle.distanceTo(pad.add(new Vector3D(0, 0, radius))) < radius + CLEARANCE) {
        return "That spot is inside or against " + obstacle.getId() + ": pick open ground";
      }
    }
    return "";
  }

  /**
   * Returns these edits with one more drone.
   *
   * @param drone the drone to add
   * @return the new edits
   * @throws NullPointerException if the drone is {@code null}
   */
  public FleetEdits add(Added drone) {
    Objects.requireNonNull(drone, "drone must not be null");
    List<Added> more = new ArrayList<>(added);
    more.add(drone);
    return new FleetEdits(more, removed);
  }

  /**
   * Returns these edits without a drone: an added one is dropped, a demonstration's is left out.
   *
   * @param id the drone's id
   * @return the new edits
   * @throws NullPointerException if the id is {@code null}
   */
  public FleetEdits remove(String id) {
    Objects.requireNonNull(id, "id must not be null");
    List<Added> fewer = new ArrayList<>(added);
    if (fewer.removeIf(a -> a.id().equals(id))) {
      return new FleetEdits(fewer, removed);
    }
    Set<String> gone = new LinkedHashSet<>(removed);
    gone.add(id);
    return new FleetEdits(added, gone);
  }

  /**
   * Decorates a scenario factory with these edits.
   *
   * @param base the factory of the demonstration's scenario
   * @return a factory that builds the scenario with these drones added and removed
   * @throws NullPointerException if the factory is {@code null}
   */
  public Function<SimulationClock, Scenario> apply(Function<SimulationClock, Scenario> base) {
    Objects.requireNonNull(base, "base must not be null");
    if (added.isEmpty() && removed.isEmpty()) {
      return base;
    }
    return clock -> {
      Scenario scenario = base.apply(clock);
      List<Pilot> pilots = new ArrayList<>();
      for (Pilot pilot : scenario.pilots()) {
        if (!removed.contains(pilot.drone().getId())) {
          pilots.add(pilot);
        }
      }
      for (Added drone : added) {
        pilots.add(new Pilot(drone.build(), NullFlightController.INSTANCE));
      }
      return new Scenario(scenario.forces(), pilots, scenario.obstacles(), scenario.zones(),
          scenario.returnHomeHeight());
    };
  }
}
