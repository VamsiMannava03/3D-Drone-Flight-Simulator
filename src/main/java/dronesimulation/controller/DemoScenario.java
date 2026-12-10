package dronesimulation.controller;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.engine.Pilot;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Force;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.GustyWind;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.world.NoFlyZone;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The demo the window opens with: a small town with two towers and two streets of houses, and
 * four quadcopters taking off from pads in the middle in seeded gusty wind, and a no-fly zone
 * around the hospital north of town that none of them crosses unless sent there.
 *
 * <p>Everything is built from the team's model: {@link Quadcopter}, the flight controllers,
 * {@link Gravity} and {@link AtmosphericDrag} with {@link GustyWind}. The same seed always gives
 * the same flight.
 */
public final class DemoScenario {

  /** The seed used when none is given. */
  public static final long DEFAULT_SEED = 42;

  /** The steady wind speed used when none is given, in m/s. */
  public static final double DEFAULT_WIND = Math.hypot(2, 1);

  /** The strongest wind the demo can be given, in m/s. */
  public static final double MAX_WIND = 12;

  private static final Vector3D WIND_DIRECTION = new Vector3D(2, 1, 0);
  private static final double HORIZONTAL_GUSTS = 1.5;
  private static final double VERTICAL_GUSTS = 0.5;

  private static final DragArea DRAG = new DragArea(0.02, 0.05);

  private DemoScenario() {
    // factory only
  }

  /**
   * Returns the factory that builds the demo, for a {@code SimulationEngine}.
   *
   * @param seed the wind's random seed
   * @return a factory that builds a fresh demo every time it is called
   */
  public static Function<SimulationClock, Scenario> factory(long seed) {
    return factory(seed, DEFAULT_WIND);
  }

  /**
   * Returns the factory that builds the demo with a chosen wind, for a {@code SimulationEngine}.
   *
   * @param seed the wind's random seed
   * @param wind the steady wind speed in m/s, from 0 to {@link #MAX_WIND}; the gusts grow with it
   * @return a factory that builds a fresh demo every time it is called
   * @throws IllegalArgumentException if the wind speed is out of range
   */
  public static Function<SimulationClock, Scenario> factory(long seed, double wind) {
    if (!(wind >= 0 && wind <= MAX_WIND)) {
      throw new IllegalArgumentException(
          "Wind must be from 0 to " + MAX_WIND + " m/s but was " + wind);
    }
    return clock -> create(seed, wind, clock);
  }

  /**
   * Builds the demo.
   *
   * @param seed the wind's random seed
   * @param clock the engine's clock, for the gusts
   * @return the scenario
   */
  public static Scenario create(long seed, SimulationClock clock) {
    return create(seed, DEFAULT_WIND, clock);
  }

  /**
   * Builds the demo with a chosen wind.
   *
   * @param seed the wind's random seed
   * @param windSpeed the steady wind speed in m/s; the gusts grow with it
   * @param clock the engine's clock, for the gusts
   * @return the scenario
   */
  static Scenario create(long seed, double windSpeed, SimulationClock clock) {
    List<Pilot> pilots = List.of(
        pilot("q1", new Vector3D(0, 0, 0), new HoverController(new Vector3D(10, 5, 15))),
        pilot("q2", new Vector3D(4, 0, 0), new WaypointController(new Vector3D(40, -28, 20))),
        // q3 holds a point, not just a height: an altitude hold drifted with the gusts into
        // Tower A
        pilot("q3", new Vector3D(0, 4, 0), new HoverController(new Vector3D(0, 4, 10))),
        pilot("q4", new Vector3D(4, 4, 0), new WaypointController(new Vector3D(-26, 28, 18))));
    return new Scenario(forces(seed, windSpeed, clock), pilots, town(), zones());
  }

  /**
   * The demo's forces: gravity, and drag in a seeded gusty wind whose gusts grow with its speed.
   *
   * @param seed the gusts' random seed
   * @param windSpeed the steady wind speed in m/s
   * @param clock the engine's clock, for the gusts
   * @return gravity, then drag in the wind
   */
  static List<Force> forces(long seed, double windSpeed, SimulationClock clock) {
    double strength = windSpeed / DEFAULT_WIND;
    GustyWind wind = new GustyWind(WIND_DIRECTION.scale(strength), HORIZONTAL_GUSTS * strength,
        VERTICAL_GUSTS * strength, 2, seed, clock);
    return List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere(), wind));
  }

  /**
   * The no-fly zones: one around the hospital's helipad, north of the town centre.
   *
   * @return the zones
   */
  static List<NoFlyZone> zones() {
    return List.of(new NoFlyZone("hospital", 20, 46, 12, 30));
  }

  /**
   * The town's buildings: two towers downtown, Elm Street with five houses on each side, and
   * Oak Court with two houses on each side.
   *
   * @return the buildings
   */
  static List<Obstacle> town() {
    List<Obstacle> town = new ArrayList<>();
    town.add(Building.block("Tower A", 30, 10, 10, 10, 28));
    town.add(Building.block("Tower D", 60, 35, 8, 8, 36));
    double[] elmX = {15, 28, 41, 54, 67};
    for (int i = 0; i < elmX.length; i++) {
      boolean twoStorey = i % 2 == 0;
      town.add(Building.house("Elm St " + (2 * i + 1), elmX[i], -18,
          twoStorey ? 10 : 9, 8, twoStorey ? 8.5 : 6.5));
      town.add(Building.house("Elm St " + (2 * i + 2), elmX[i], -38,
          twoStorey ? 9 : 10, 8, twoStorey ? 6.5 : 8.5));
    }
    town.add(Building.house("Oak Ct 1", -40, 21, 8, 10, 7.5));
    town.add(Building.house("Oak Ct 3", -40, 34, 8, 10, 8.5));
    town.add(Building.house("Oak Ct 2", -12, 21, 8, 10, 6.5));
    town.add(Building.house("Oak Ct 4", -12, 34, 8, 10, 8.5));
    return town;
  }

  private static Pilot pilot(String id, Vector3D pad, FlightController controller) {
    Quadcopter drone = new Quadcopter(id, 1.5, 30, 0.3, DRAG, pad);
    // A stopgap: the drone is put straight into FLYING on its pad so the controller can fly it.
    // Missions should drive take-off and landing through MissionRunner instead (issue #41).
    drone.takeOff();
    drone.climbComplete();
    return new Pilot(drone, controller);
  }
}
