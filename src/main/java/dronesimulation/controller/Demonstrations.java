package dronesimulation.controller;

import dronesimulation.controller.Demonstration.Step;
import dronesimulation.model.Vector3D;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.Pilot;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionStep;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.SimulationClock;
import java.util.List;

/**
 * The demonstrations the window offers, one for each thing the simulator does: flying a mission,
 * wind and repeatability, collisions, the battery and no-fly zones, and free flight over the
 * town. Each is built from the team's model and the demo town, and each run of one is the same.
 */
public final class Demonstrations {

  /** The drones in the wind demonstration. */
  private static final List<String> PATROL = List.of("q1", "q2", "q3", "q4");

  /** Flying a mission: take off, fly, hover and land. */
  public static final Demonstration MISSION = new Demonstration("Take-off and landing",
      "Two drones fly a full mission under gravity, thrust and drag: they take off from their"
          + " pads, fly out, hover, come back and land.",
      List.of(
          new Step("q1 and q2 take off from their pads",
              s -> happened(s, "q1", FlightEvent.Kind.TAKE_OFF)
                  && happened(s, "q2", FlightEvent.Kind.TAKE_OFF)),
          new Step("Both climb and fly out to their points",
              s -> count(s, "q1", FlightEvent.Kind.MISSION_STEP_DONE) >= 2
                  && count(s, "q2", FlightEvent.Kind.MISSION_STEP_DONE) >= 2),
          new Step("They hover there for a few seconds, then fly back",
              s -> count(s, "q1", FlightEvent.Kind.MISSION_STEP_DONE) >= 4
                  && count(s, "q2", FlightEvent.Kind.MISSION_STEP_DONE) >= 4),
          new Step("Both land back on their pads",
              s -> happened(s, "q1", FlightEvent.Kind.LANDED)
                  && happened(s, "q2", FlightEvent.Kind.LANDED)),
          Step.tryThis("Add wind (Breezy or Strong) and watch them fight it on the way")),
      "Both missions complete: each drone lands back on its own pad, and the report shows how far"
          + " and how high it flew.",
      0, DemoScenario.DEFAULT_SEED, Demonstrations::mission);

  /** Wind and repeatability: four drones fly patrol loops round the town in gusty wind. */
  public static final Demonstration WIND = new Demonstration("Wind and repeatability",
      "Four drones fly patrol loops round the town in gusty wind from a seeded generator. The"
          + " gusts push them off their lines and their controllers steer back. The same seed"
          + " always gives exactly the same flight.",
      List.of(
          new Step("The four drones take off from their pads",
              s -> PATROL.stream().allMatch(id -> happened(s, id, FlightEvent.Kind.TAKE_OFF))),
          new Step("Each flies out to the first corner of its loop",
              s -> PATROL.stream().allMatch(
                  id -> count(s, id, FlightEvent.Kind.MISSION_STEP_DONE) >= 2)),
          new Step("The gusts push them sideways; they steer back and fly the rest of the loop",
              s -> PATROL.stream().allMatch(
                  id -> count(s, id, FlightEvent.Kind.MISSION_STEP_DONE) >= 5)),
          new Step("All four come home and land on their pads",
              s -> PATROL.stream().allMatch(id -> happened(s, id, FlightEvent.Kind.LANDED))),
          Step.tryThis("Press restart: the flight repeats exactly, gust for gust"),
          Step.tryThis("Pick another seed, or Storm, and compare the paths and the telemetry")),
      "Every drone flies its whole loop and lands home. A new seed gives different gusts and"
          + " different wobbles; the same seed gives the same flight every time.",
      DemoScenario.DEFAULT_WIND, DemoScenario.DEFAULT_SEED, Demonstrations::patrol);

  /** Collisions: a drone into a tower and two drones head-on. */
  public static final Demonstration COLLISIONS = new Demonstration("Collisions",
      "Any contact is a crash: one drone flies into Tower A, and two others fly head-on at each"
          + " other. The wrecks stop where they hit and fall.",
      List.of(
          new Step("c1 hits Tower A and crashes",
              s -> happened(s, "c1", FlightEvent.Kind.CRASHED)),
          new Step("c2 and c3 meet head-on and both crash",
              s -> happened(s, "c2", FlightEvent.Kind.CRASHED)
                  && happened(s, "c3", FlightEvent.Kind.CRASHED)),
          new Step("The three wrecks fall to the ground",
              s -> s.drones().stream().allMatch(d -> d.crashed() && d.position().z() <= 0)),
          Step.tryThis("Open the report: each crash is listed with what it hit")),
      "Three crashes, each in the log with its cause, and three wrecks on the ground.",
      0, DemoScenario.DEFAULT_SEED, Demonstrations::collisions);

  /** The battery: a small battery runs flat, a full-size one does not. */
  public static final Demonstration BATTERY = new Demonstration("Battery",
      "The battery drains with the throttle. b1 has a tiny battery and b2 a normal one; both take"
          + " off and hover.",
      List.of(
          new Step("Both drones take off and hover",
              s -> happened(s, "b1", FlightEvent.Kind.TAKE_OFF)
                  && happened(s, "b2", FlightEvent.Kind.TAKE_OFF)),
          new Step("b1 drops below 20 % and reports a low battery",
              s -> happened(s, "b1", FlightEvent.Kind.LOW_BATTERY)),
          new Step("b1 runs flat: its motors stop and it falls",
              s -> happened(s, "b1", FlightEvent.Kind.BATTERY_DEPLETED)),
          new Step("b2, with a full-size battery, keeps hovering",
              s -> happened(s, "b1", FlightEvent.Kind.BATTERY_DEPLETED)
                  && drone(s, "b2").active() && !drone(s, "b2").crashed()),
          Step.tryThis("Watch the battery bars on the cards turn amber, then red")),
      "b1 warns at 20 %, runs flat and falls; b2 hovers on with most of its battery left.",
      0, DemoScenario.DEFAULT_SEED, Demonstrations::battery);

  /** No-fly zones: one drone through the hospital zone, one above it. */
  public static final Demonstration ZONES = new Demonstration("No-fly zone",
      "Drones are told when they enter and leave a no-fly zone. z1 flies through the hospital"
          + " zone; z2 flies the same way above its 30 m ceiling.",
      List.of(
          new Step("Both drones take off and fly to the west of the hospital",
              s -> count(s, "z1", FlightEvent.Kind.MISSION_STEP_DONE) >= 2
                  && count(s, "z2", FlightEvent.Kind.MISSION_STEP_DONE) >= 2),
          new Step("z1 enters the hospital zone",
              s -> happened(s, "z1", FlightEvent.Kind.ZONE_ENTERED)),
          new Step("z1 leaves it on the other side",
              s -> happened(s, "z1", FlightEvent.Kind.ZONE_EXITED)),
          new Step("z2 crosses above the ceiling and never enters",
              s -> count(s, "z2", FlightEvent.Kind.MISSION_STEP_DONE) >= 3
                  && !happened(s, "z2", FlightEvent.Kind.ZONE_ENTERED)),
          Step.tryThis("Send any drone into the red column and watch its card")),
      "z1 is logged entering and leaving the zone, with a red badge while inside; z2 never is.",
      0, DemoScenario.DEFAULT_SEED, Demonstrations::zones);

  /** Free flight: the demo town, to try anything. */
  public static final Demonstration FREE = new Demonstration("Free flight",
      "The town with four drones holding their points and a plane flying out from its field,"
          + " for trying things out.",
      List.of(
          Step.tryThis("Select a drone and double-click the map to send it somewhere"),
          Step.tryThis("Build a mission in the mission card and fly it"),
          Step.tryThis("Drag the timeline back, give another order, and compare")),
      "Whatever you make of it: every order and its result is in the log and the report.",
      DemoScenario.DEFAULT_WIND, DemoScenario.DEFAULT_SEED,
      (seed, wind, clock) -> DemoScenario.create(seed, wind, clock));

  /** Every demonstration, in the order the window lists them. */
  public static final List<Demonstration> ALL =
      List.of(MISSION, WIND, COLLISIONS, BATTERY, ZONES, FREE);

  /** A battery so small that hovering empties it in about 20 s, in Wh. */
  static final double TINY_BATTERY = 0.8;

  private Demonstrations() {
  }

  private static Scenario mission(long seed, double wind, SimulationClock clock) {
    List<Pilot> pilots = List.of(
        onMission(quad("q1", new Vector3D(0, 0, 0)), new TakeOffStep(15),
            new GoToStep(new Vector3D(-30, -10, 15)), new HoverStep(3),
            new GoToStep(new Vector3D(0, 0, 15)), new LandStep()),
        onMission(quad("q2", new Vector3D(4, 0, 0)), new TakeOffStep(20),
            new GoToStep(new Vector3D(45, 0, 20)), new HoverStep(3),
            new GoToStep(new Vector3D(4, 0, 20)), new LandStep()));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  private static Scenario patrol(long seed, double wind, SimulationClock clock) {
    List<Pilot> pilots = List.of(
        // south-west, over open ground
        loop("q1", new Vector3D(0, 0, 0), 15, new Vector3D(-30, -10, 0),
            new Vector3D(-30, -50, 0), new Vector3D(0, -50, 0)),
        // south-east, over Elm Street
        loop("q2", new Vector3D(4, 0, 0), 20, new Vector3D(10, -28, 0),
            new Vector3D(70, -28, 0), new Vector3D(70, -50, 0)),
        // north-west, over Oak Court
        loop("q3", new Vector3D(0, 4, 0), 14, new Vector3D(-26, 15, 0),
            new Vector3D(-26, 42, 0), new Vector3D(0, 42, 0)),
        // west, the widest loop
        loop("q4", new Vector3D(4, 4, 0), 18, new Vector3D(-50, 5, 0),
            new Vector3D(-55, -30, 0), new Vector3D(-15, -25, 0)));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  /** A drone that takes off, flies round three corners at one height, comes home and lands. */
  private static Pilot loop(String id, Vector3D pad, double height, Vector3D a, Vector3D b,
      Vector3D c) {
    Vector3D up = new Vector3D(0, 0, height);
    return onMission(quad(id, pad), new TakeOffStep(height), new GoToStep(a.add(up)),
        new GoToStep(b.add(up)), new GoToStep(c.add(up)), new GoToStep(pad.add(up)),
        new LandStep());
  }

  private static Scenario collisions(long seed, double wind, SimulationClock clock) {
    List<Pilot> pilots = List.of(
        flying("c1", new Vector3D(0, 10, 10), new Vector3D(50, 10, 10)),
        flying("c2", new Vector3D(-10, -60, 12), new Vector3D(30, -60, 12)),
        flying("c3", new Vector3D(30, -60, 12), new Vector3D(-10, -60, 12)));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  private static Scenario battery(long seed, double wind, SimulationClock clock) {
    Drone tiny = new DroneBuilder(DroneType.QUADCOPTER, "b1").position(new Vector3D(0, 0, 0))
        .battery(TINY_BATTERY, DroneType.QUADCOPTER.fullThrottlePower()).build();
    List<Pilot> pilots = List.of(
        onMission(tiny, new TakeOffStep(12), new HoverStep(120), new LandStep()),
        onMission(quad("b2", new Vector3D(4, 0, 0)), new TakeOffStep(12), new HoverStep(120),
            new LandStep()));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  private static Scenario zones(long seed, double wind, SimulationClock clock) {
    List<Pilot> pilots = List.of(
        onMission(quad("z1", new Vector3D(0, 0, 0)), new TakeOffStep(15),
            new GoToStep(new Vector3D(-5, 46, 15)), new GoToStep(new Vector3D(45, 46, 15)),
            new LandStep()),
        onMission(quad("z2", new Vector3D(4, 0, 0)), new TakeOffStep(35),
            new GoToStep(new Vector3D(-5, 50, 35)), new GoToStep(new Vector3D(45, 50, 35)),
            new LandStep()));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  private static Drone quad(String id, Vector3D pad) {
    return new DroneBuilder(DroneType.QUADCOPTER, id).position(pad).build();
  }

  private static Pilot onMission(Drone drone, MissionStep... steps) {
    return Pilot.onMission(drone, new MissionPlan(List.of(steps)));
  }

  /** A drone already flying at its start, sent straight to a point. */
  private static Pilot flying(String id, Vector3D start, Vector3D target) {
    Drone drone = quad(id, start);
    drone.takeOff();
    drone.climbComplete();
    return new Pilot(drone, new WaypointController(target));
  }

  private static boolean happened(WorldSnapshot s, String id, FlightEvent.Kind kind) {
    return count(s, id, kind) > 0;
  }

  private static long count(WorldSnapshot s, String id, FlightEvent.Kind kind) {
    return s.events().stream().filter(e -> e.droneId().equals(id) && e.kind() == kind).count();
  }

  private static DroneSnapshot drone(WorldSnapshot s, String id) {
    return s.drones().stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
  }
}
