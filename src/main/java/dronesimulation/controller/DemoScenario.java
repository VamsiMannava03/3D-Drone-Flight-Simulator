package dronesimulation.controller;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.engine.Pilot;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Force;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.GustyWind;
import dronesimulation.model.physics.LiftForce;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.world.NoFlyZone;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * The demo the window opens with: a small town with two towers and two streets of houses, four
 * quadcopters taking off from pads in the middle, and a fixed-wing plane flying a mission from a
 * field at the south-west edge of the town, all in seeded gusty wind, and a no-fly zone around
 * the hospital north of town that none of them crosses unless sent there.
 *
 * <p>Everything is built from the team's model: {@link Quadcopter}, the flight controllers,
 * {@link Gravity} and {@link AtmosphericDrag} with {@link GustyWind}, and {@link LiftForce} for the
 * plane's wing (it gives nothing to the quadcopters). The plane is launched by catapult to the
 * west, or into the wind when there is one, climbs to 30 m, flies to a point west of the town and
 * lands beyond it; its mission knows the wind ({@link AirData}). The same seed always gives the
 * same flight.
 */
public final class DemoScenario {

  /** The seed used when none is given. */
  public static final long DEFAULT_SEED = 42;

  /** The wind used when none is given: a light west wind with moderate gusts. */
  public static final Wind DEFAULT_WIND =
      new Wind(Math.hypot(2, 1), Compass.WEST, Wind.Gusts.MODERATE);

  /** The strongest wind the demo can be given, in m/s. */
  public static final double MAX_WIND = Wind.MAX_SPEED;

  private static final DragArea DRAG = new DragArea(0.02, 0.05);

  /** Where the plane is launched: a field at the south-west edge of the town, clear of it. */
  static final Vector3D PLANE_FIELD = new Vector3D(-40, -60, 0);

  /** The corner shop's name. */
  public static final String SHOP = "Corner Shop";

  /** The pad in front of the corner shop, where delivery drones land to load parcels. */
  static final Vector3D SHOP_PAD = new Vector3D(-70, 1, 0);

  /** The point west of the town the plane flies to; it lands ahead of where it gets there. */
  static final Vector3D PLANE_TARGET = new Vector3D(-220, -60, 30);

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
   * Returns the factory that builds the demo with the default wind at another speed.
   *
   * @param seed the wind's random seed
   * @param speed the steady wind speed in m/s, from 0 to {@link #MAX_WIND}
   * @return a factory that builds a fresh demo every time it is called
   * @throws IllegalArgumentException if the wind speed is out of range
   */
  public static Function<SimulationClock, Scenario> factory(long seed, double speed) {
    return factory(seed, DEFAULT_WIND.withSpeed(speed));
  }

  /**
   * Returns the factory that builds the demo with a chosen wind, for a {@code SimulationEngine}.
   *
   * @param seed the wind's random seed
   * @param wind the wind, not {@code null}
   * @return a factory that builds a fresh demo every time it is called
   * @throws NullPointerException if the wind is {@code null}
   */
  public static Function<SimulationClock, Scenario> factory(long seed, Wind wind) {
    Objects.requireNonNull(wind, "wind must not be null");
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
   * @param setting the wind
   * @param clock the engine's clock, for the gusts
   * @return the scenario
   */
  static Scenario create(long seed, Wind setting, SimulationClock clock) {
    GustyWind wind = setting.field(seed, clock);
    StandardAtmosphere air = new StandardAtmosphere();
    List<Pilot> pilots = List.of(
        pilot("q1", new Vector3D(0, 0, 0), new HoverController(new Vector3D(10, 5, 15))),
        pilot("q2", new Vector3D(4, 0, 0), new WaypointController(new Vector3D(40, -28, 20))),
        // q3 holds a point, not just a height: an altitude hold drifted with the gusts into
        // Tower A
        pilot("q3", new Vector3D(0, 4, 0), new HoverController(new Vector3D(0, 4, 10))),
        pilot("q4", new Vector3D(4, 4, 0), new WaypointController(new Vector3D(-26, 28, 18))),
        plane(new AirData(air, wind)));
    return new Scenario(forces(air, wind), pilots, town(), zones());
  }

  /**
   * The demo's forces in a fresh seeded gusty wind: gravity, drag in the wind, and lift for any
   * winged drone.
   *
   * @param seed the gusts' random seed
   * @param wind the wind
   * @param clock the engine's clock, for the gusts
   * @return gravity, then drag and lift in the wind
   */
  static List<Force> forces(long seed, Wind wind, SimulationClock clock) {
    return forces(new StandardAtmosphere(), wind.field(seed, clock));
  }

  private static List<Force> forces(StandardAtmosphere air, GustyWind wind) {
    return List.of(new Gravity(), new AtmosphericDrag(air, wind), new LiftForce(air, wind));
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
   * The town's buildings: two towers downtown, Elm Street with five houses on each side, Oak
   * Court with two houses on each side, and the corner shop at the west edge of town.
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
    // its front faces north, onto the shop's pad
    town.add(Building.shop(SHOP, SHOP_PAD.x(), SHOP_PAD.y() - 9, 12, 8, 5));
    return town;
  }

  /** The plane: launched from the field, it climbs, flies west of the town and lands. */
  private static Pilot plane(AirData air) {
    Drone plane = new DroneBuilder(DroneType.FIXED_WING, "p1").position(PLANE_FIELD).build();
    plane.setThrustDirection(new Vector3D(-1, 0, 0));
    MissionPlan mission = new MissionPlan(List.of(new TakeOffStep(30), new GoToStep(PLANE_TARGET),
        new LandStep()));
    return Pilot.onMission(plane, mission, air);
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
