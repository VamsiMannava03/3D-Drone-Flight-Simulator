package dronesimulation.controller;

import dronesimulation.controller.Demonstration.Step;
import dronesimulation.model.Vector3D;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.Pilot;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.missions.DropPayloadStep;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionStep;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.world.NoFlyZone;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The demonstrations the window offers, one for each thing the simulator does: flying a mission,
 * wind and repeatability, collisions, the battery and no-fly zones, and free flight over the
 * town. Each is built from the team's model and the demo town, and each run of one is the same.
 */
public final class Demonstrations {

  /** How far outside the zone z1's route round it stays, in m. */
  static final double ZONE_MARGIN = 6;

  /** How many points z1's route round the zone has, from its west to its east side. */
  static final int DETOUR_POINTS = 5;

  /** The delivery drone's battery, in Wh: small enough to run low before the trip ends. */
  static final double DELIVERY_BATTERY = 4;

  /**
   * How high the delivery drone flies home, in m: its cruising height, above the houses; its way
   * home from the drop point passes no tower.
   */
  static final double DELIVERY_SAFE_HEIGHT = 15;

  /** How long the delivery drone hovers after the drop, in s. */
  static final double DELIVERY_HOVER = 10;

  /** The delivery's first waypoint, far out over the fields south-west of town. */
  static final Vector3D FAR_POINT = new Vector3D(-80, -60, 15);

  /** Where the parcel is dropped, at the edge of town just south of the pad. */
  static final Vector3D DROP_POINT = new Vector3D(4, -12, 15);

  /** The parcel the delivery drone carries, in kg. */
  static final double PARCEL = 0.5;

  /** The drones in the wind demonstration. */
  /** The use case's wind (SRS): 5 m/s from the west with light gusts. */
  static final Wind DELIVERY_WIND = new Wind(5, Compass.WEST, Wind.Gusts.LIGHT);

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
      Wind.CALM, DemoScenario.DEFAULT_SEED, Demonstrations::mission);

  /** The delivery from the requirements' use case: a payload drop, then home on low battery. */
  public static final Demonstration DELIVERY = new Demonstration("Delivery and return home",
      "A quadcopter carries a 0.5 kg parcel through a 5 m/s wind: take off, fly out over the"
          + " fields, drop the parcel at the edge of town, hover 10 s, come back and land. Its"
          + " battery is small: when it drops below 20 % the drone abandons the rest of the"
          + " mission and flies home by itself.",
      List.of(
          new Step("d1 takes off carrying the 0.5 kg parcel",
              s -> happened(s, "d1", FlightEvent.Kind.TAKE_OFF)),
          new Step("It flies out over the fields to the far waypoint, fighting the wind",
              s -> count(s, "d1", FlightEvent.Kind.MISSION_STEP_DONE) >= 2),
          new Step("It comes back to the edge of town and drops the parcel: 0.5 kg lighter, it"
              + " needs less thrust to hover",
              s -> happened(s, "d1", FlightEvent.Kind.PAYLOAD_DROPPED)),
          new Step("The battery falls below 20 % and it warns",
              s -> happened(s, "d1", FlightEvent.Kind.LOW_BATTERY)),
          new Step("It abandons the rest of the mission and heads home",
              s -> happened(s, "d1", FlightEvent.Kind.RETURN_HOME)),
          new Step("It lands safely on its pad",
              s -> happened(s, "d1", FlightEvent.Kind.RETURN_HOME)
                  && happened(s, "d1", FlightEvent.Kind.LANDED)
                  && drone(s, "d1").map(d -> !d.crashed()).orElse(false)),
          Step.tryThis("Watch d1's card: at the drop its mass falls from 2.00 to 1.50 kg, and the"
              + " throttle it needs to hover falls with it"),
          Step.tryThis("Try Storm: it still gets home, and the report shows what it cost")),
      "The parcel is delivered, the low battery is caught in time, and d1 lands home; the log"
          + " shows the drop, the warning, the return-home decision and the landing.",
      DELIVERY_WIND, DemoScenario.DEFAULT_SEED, deliveryWith(Demonstrations.DELIVERY_BATTERY));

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
      "Any contact is a crash: two drones fly head-on at each other, and another flies into"
          + " Tower A. The wrecks stop where they hit and fall.",
      List.of(
          new Step("c2 and c3 meet head-on and both crash",
              s -> happened(s, "c2", FlightEvent.Kind.CRASHED)
                  && happened(s, "c3", FlightEvent.Kind.CRASHED)),
          new Step("c1 hits Tower A and crashes",
              s -> happened(s, "c1", FlightEvent.Kind.CRASHED)),
          new Step("The three wrecks fall to the ground",
              s -> Stream.of("c1", "c2", "c3").allMatch(id -> drone(s, id)
                  .map(d -> d.crashed() && d.position().z() <= 0).orElse(false))),
          Step.tryThis("Open the report: each crash is listed with what it hit")),
      "Three crashes, each in the log with its cause, and three wrecks on the ground.",
      Wind.CALM, DemoScenario.DEFAULT_SEED, Demonstrations::collisions);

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
          new Step("b1 runs flat: its motors stop, it falls and crashes",
              s -> happened(s, "b1", FlightEvent.Kind.CRASHED)),
          new Step("b2, with a full-size battery, keeps hovering",
              s -> happened(s, "b1", FlightEvent.Kind.BATTERY_DEPLETED)
                  && drone(s, "b2").map(d -> d.active() && !d.crashed()).orElse(false)),
          Step.tryThis("Watch the battery bars on the cards turn amber, then red")),
      "b1 warns at 20 %, runs flat and falls; b2 hovers on with most of its battery left.",
      Wind.CALM, DemoScenario.DEFAULT_SEED, Demonstrations::battery);

  /** No-fly zones: one drone flies round the hospital zone, one above it. */
  public static final Demonstration ZONES = new Demonstration("No-fly zone",
      "Both drones must cross to the east of the hospital without entering its no-fly zone. z1,"
          + " low at 15 m, flies a route round the north side of the zone; z2 flies straight over"
          + " it, above its 30 m ceiling.",
      List.of(
          new Step("Both drones take off and fly to the west of the hospital",
              s -> count(s, "z1", FlightEvent.Kind.MISSION_STEP_DONE) >= 2
                  && count(s, "z2", FlightEvent.Kind.MISSION_STEP_DONE) >= 2),
          new Step("z1 swings round the north side, keeping " + (int) ZONE_MARGIN
              + " m outside the zone",
              s -> count(s, "z1", FlightEvent.Kind.MISSION_STEP_DONE) >= 2 + DETOUR_POINTS / 2 + 1
                  && !happened(s, "z1", FlightEvent.Kind.ZONE_ENTERED)),
          new Step("z1 comes out on the east side without ever entering",
              s -> count(s, "z1", FlightEvent.Kind.MISSION_STEP_DONE) >= 3 + DETOUR_POINTS
                  && !happened(s, "z1", FlightEvent.Kind.ZONE_ENTERED)),
          new Step("z2 crosses above the ceiling and never enters",
              s -> count(s, "z2", FlightEvent.Kind.MISSION_STEP_DONE) >= 3
                  && !happened(s, "z2", FlightEvent.Kind.ZONE_ENTERED)),
          new Step("Both land east of the hospital",
              s -> happened(s, "z1", FlightEvent.Kind.LANDED)
                  && happened(s, "z2", FlightEvent.Kind.LANDED)
                  && !happened(s, "z1", FlightEvent.Kind.ZONE_ENTERED)
                  && !happened(s, "z2", FlightEvent.Kind.ZONE_ENTERED)),
          Step.tryThis("Send a drone straight into the red column and watch its card and the log")),
      "Both drones reach the far side and land, and neither is ever logged entering the zone.",
      Wind.CALM, DemoScenario.DEFAULT_SEED, Demonstrations::zones);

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

  /**
   * The requirements' use case from the very start: an empty world with only the ground, where
   * the user adds a drone, sets the wind, builds a mission and flies it. Drones low on battery
   * are sent home.
   */
  public static final Demonstration EMPTY = new Demonstration("Empty world: the use case",
      "Only the ground: build the use case yourself. Add a quadcopter with a 0.5 kg payload, set"
          + " the wind to 5 m/s from the west with light gusts, then give it a mission: take off"
          + " to 15 m, two waypoints, drop the payload, hover 10 s, come back and land.",
      List.of(
          new Step("Add a quadcopter in the Fleet card, with a 0.5 kg payload",
              s -> !s.drones().isEmpty()),
          Step.tryThis("Check its specs on its card: mass, max thrust and battery capacity"),
          Step.tryThis("In Adjust, pick Breezy (5 m/s), from the west, with light gusts"),
          new Step("Build its mission in the Mission card, check it, and fly it",
              s -> s.events().stream().anyMatch(e -> e.kind() == FlightEvent.Kind.TAKE_OFF)),
          new Step("It drops the payload: lighter, it needs less thrust to hover",
              s -> s.events().stream()
                  .anyMatch(e -> e.kind() == FlightEvent.Kind.PAYLOAD_DROPPED)),
          new Step("It lands safely",
              s -> s.events().stream().anyMatch(e -> e.kind() == FlightEvent.Kind.LANDED)
                  && s.drones().stream().noneMatch(DroneSnapshot::crashed)),
          Step.tryThis("Press R: the run plays again exactly the same")),
      "Your drone flies your mission through your wind; the log shows every step, and a rerun"
          + " gives exactly the same flight.",
      Wind.CALM, DemoScenario.DEFAULT_SEED, Demonstrations::empty);

  /** Every demonstration, in the order the window lists them. */
  public static final List<Demonstration> ALL =
      List.of(MISSION, DELIVERY, WIND, COLLISIONS, BATTERY, ZONES, FREE, EMPTY);

  /** A battery so small that hovering empties it in about 20 s, in Wh. */
  static final double TINY_BATTERY = 0.8;

  private Demonstrations() {
  }

  private static Scenario empty(long seed, Wind wind, SimulationClock clock) {
    return new Scenario(DemoScenario.forces(seed, wind, clock), List.of(), List.of(), List.of(),
        ReturnHome.DEFAULT_HEIGHT);
  }

  private static Scenario mission(long seed, Wind wind, SimulationClock clock) {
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

  /** The delivery, with a battery of the given capacity in Wh. */
  static Demonstration.Builder deliveryWith(double capacity) {
    return deliveryWith(capacity, DELIVERY_HOVER);
  }

  /** The delivery, with a battery of the given capacity in Wh and a hover of the given time. */
  static Demonstration.Builder deliveryWith(double capacity, double hover) {
    return (seed, wind, clock) -> {
      Vector3D pad = new Vector3D(0, 0, 0);
      Drone d1 = new DroneBuilder(DroneType.QUADCOPTER, "d1").position(pad)
          .battery(capacity, DroneType.QUADCOPTER.fullThrottlePower()).build();
      d1.attachPayload(new Payload(PARCEL));
      Pilot pilot = onMission(d1, new TakeOffStep(15),
          new GoToStep(FAR_POINT), new GoToStep(DROP_POINT),
          new DropPayloadStep(), new HoverStep(hover), new GoToStep(new Vector3D(0, 0, 15)),
          new LandStep());
      return new Scenario(DemoScenario.forces(seed, wind, clock), List.of(pilot),
          DemoScenario.town(), DemoScenario.zones(), DELIVERY_SAFE_HEIGHT);
    };
  }

  private static Scenario patrol(long seed, Wind wind, SimulationClock clock) {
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

  private static Scenario collisions(long seed, Wind wind, SimulationClock clock) {
    List<Pilot> pilots = List.of(
        flying("c1", new Vector3D(0, 10, 10), new Vector3D(50, 10, 10)),
        flying("c2", new Vector3D(-10, -60, 12), new Vector3D(30, -60, 12)),
        flying("c3", new Vector3D(30, -60, 12), new Vector3D(-10, -60, 12)));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  private static Scenario battery(long seed, Wind wind, SimulationClock clock) {
    Drone tiny = new DroneBuilder(DroneType.QUADCOPTER, "b1").position(new Vector3D(0, 0, 0))
        .battery(TINY_BATTERY, DroneType.QUADCOPTER.fullThrottlePower()).build();
    List<Pilot> pilots = List.of(
        onMission(tiny, new TakeOffStep(12), new HoverStep(120), new LandStep()),
        onMission(quad("b2", new Vector3D(4, 0, 0)), new TakeOffStep(12), new HoverStep(120),
            new LandStep()));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  private static Scenario zones(long seed, Wind wind, SimulationClock clock) {
    NoFlyZone hospital = DemoScenario.zones().get(0);
    List<MissionStep> lowRoute = new ArrayList<>();
    lowRoute.add(new TakeOffStep(15));
    lowRoute.add(new GoToStep(new Vector3D(-5, 46, 15)));
    for (Vector3D point : roundTheNorth(hospital, ZONE_MARGIN, 15)) {
      lowRoute.add(new GoToStep(point));
    }
    lowRoute.add(new GoToStep(new Vector3D(45, 46, 15)));
    lowRoute.add(new LandStep());
    List<Pilot> pilots = List.of(
        Pilot.onMission(quad("z1", new Vector3D(0, 0, 0)), new MissionPlan(lowRoute)),
        onMission(quad("z2", new Vector3D(4, 0, 0)), new TakeOffStep(35),
            new GoToStep(new Vector3D(-5, 50, 35)), new GoToStep(new Vector3D(45, 50, 35)),
            new LandStep()));
    return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
        DemoScenario.zones());
  }

  /**
   * Points on a half circle round the north side of a zone, from its west side to its east side,
   * far enough out that the straight lines between them stay outside the zone by the margin.
   */
  static List<Vector3D> roundTheNorth(NoFlyZone zone, double margin, double height) {
    double halfStep = Math.PI / (DETOUR_POINTS - 1) / 2;
    // the middle of each straight line is closest to the zone: put it at radius + margin
    double radius = (zone.radius() + margin) / Math.cos(halfStep);
    List<Vector3D> points = new ArrayList<>();
    for (int i = 0; i < DETOUR_POINTS; i++) {
      double angle = Math.PI - i * Math.PI / (DETOUR_POINTS - 1);
      points.add(new Vector3D(zone.centreX() + radius * Math.cos(angle),
          zone.centreY() + radius * Math.sin(angle), height));
    }
    return points;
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

  /** The drone with this id, or nothing if the user took it away. */
  private static Optional<DroneSnapshot> drone(WorldSnapshot s, String id) {
    return s.drones().stream().filter(d -> d.id().equals(id)).findFirst();
  }
}
