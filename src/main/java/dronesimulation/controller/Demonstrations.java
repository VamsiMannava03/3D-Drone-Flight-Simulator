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
import dronesimulation.model.missions.PickUpPayloadStep;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.PhysicsConstants;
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
  static final double DELIVERY_BATTERY = 4.2;

  /**
   * How high the delivery drone cruises and flies home, in m: above the houses and the shop, and
   * its ways between the depot, the shop and the house pass no tower.
   */
  static final double DELIVERY_SAFE_HEIGHT = 15;

  /**
   * How high the delivery drone flies home from the house, in m: above the street, below which
   * the houses on both sides stand, so the short trip home fits in the battery's last 20 %.
   */
  static final double DELIVERY_HOME_HEIGHT = 10;

  /** How long the delivery drone hovers at the doorstep after the drop, in s. */
  static final double DELIVERY_HOVER = 10;

  /** Where the delivery drone lives: a pad at the west end of Elm Street, near the house. */
  static final Vector3D DEPOT = new Vector3D(2, -28, 0);

  /** The house the corner shop's parcel goes to: the first house on Elm Street. */
  public static final String DELIVERY_HOUSE = "Elm St 1";

  /** Where the parcel is left: on the ground at Elm St 1's front door, on the street side. */
  static final Vector3D DOORSTEP = new Vector3D(15, -25.5, 0);

  /** How low the drone comes down over the doorstep to drop the parcel, in m. */
  static final double DROP_HEIGHT = 3;

  /** The parcel's usual mass, in kg: the use case's 0.5 kg payload. */
  public static final double PARCEL = 0.5;

  /** The heaviest parcel the window lets the user weigh, in kg. */
  public static final double MAX_PARCEL = 3;

  /**
   * Returns the heaviest parcel the delivery quadcopter can fly with, in kg: loaded, it may need
   * at most {@link PickUpPayloadStep#MAX_LOAD_SHARE} of its thrust to hover.
   *
   * @return the heaviest parcel, in kg
   */
  public static double heaviestParcel() {
    return PickUpPayloadStep.MAX_LOAD_SHARE * DroneType.QUADCOPTER.maxThrust()
        / PhysicsConstants.GRAVITY - DroneType.QUADCOPTER.mass();
  }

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

  /**
   * The delivery from the requirements' use case, given a meaning: a drone collects a parcel at
   * the corner shop and takes it to a house, then flies home on low battery.
   */
  public static final Demonstration DELIVERY = new Demonstration("Delivery: shop to house",
      "A quadcopter flies from its depot at the end of Elm Street to the " + DemoScenario.SHOP
          + " at the west edge, lands on the shop's pad and loads a parcel. It flies the parcel"
          + " through a 5 m/s wind to " + DELIVERY_HOUSE + ", comes down to the front door,"
          + " drops it and hovers 10 s, then flies home. A heavier parcel needs more throttle and"
          + " drains the battery faster; one too heavy to fly with is refused at the shop. The"
          + " battery is small: below 20 % the drone abandons the rest of the trip and flies home"
          + " by itself.",
      List.of(
          new Step("d1 flies from the depot to the " + DemoScenario.SHOP + " and lands there",
              s -> count(s, "d1", FlightEvent.Kind.LANDED) >= 1),
          new Step("It loads the parcel on the shop's pad",
              s -> happened(s, "d1", FlightEvent.Kind.PAYLOAD_PICKED_UP)),
          new Step("It takes off with the parcel and flies to " + DELIVERY_HOUSE
              + ", heading into the wind",
              s -> count(s, "d1", FlightEvent.Kind.MISSION_STEP_DONE) >= 6),
          new Step("It comes down to the front door and drops the parcel: lighter, it needs less"
              + " thrust to hover",
              s -> happened(s, "d1", FlightEvent.Kind.PAYLOAD_DROPPED)),
          new Step("While it hovers at the door the battery falls below 20 %: it warns",
              s -> happened(s, "d1", FlightEvent.Kind.LOW_BATTERY)),
          new Step("It cuts the hover short and heads straight home along the street",
              s -> happened(s, "d1", FlightEvent.Kind.RETURN_HOME)),
          new Step("It lands safely back at the depot",
              s -> happened(s, "d1", FlightEvent.Kind.RETURN_HOME)
                  && count(s, "d1", FlightEvent.Kind.LANDED) >= 2
                  && drone(s, "d1").map(d -> !d.crashed()).orElse(false)),
          Step.tryThis("Watch d1's card: with the parcel its mass and hover throttle go up; at"
              + " the door they fall again"),
          Step.tryThis("Weigh the parcel at 0.6 kg: the battery runs low as it drops it. At 0.7 kg"
              + " it runs low before the door, turns home with the parcel and runs flat on the"
              + " way. At 1.5 kg it is too heavy to take: the drone leaves it at the shop and"
              + " flies home empty"),
          Step.tryThis("Turn the wind up to Strong, then Storm: the drone leans into it and works"
              + " harder. A storm drains the battery before the door, and it falls short of"
              + " home")),
      "The parcel reaches " + DELIVERY_HOUSE + "'s front door, the low battery is caught in time,"
          + " and d1 lands back at the depot; the log shows the pickup, the drop, the warning, the"
          + " return-home decision and the landing.",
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

  /** The battery: a half-charged drone touring the town is called home when it runs low. */
  public static final Demonstration BATTERY = new Demonstration("Battery",
      "The battery drains with the throttle. b1 sets off half charged and b2 fully charged; both"
          + " fly laps of a tour round the town. Below 20 % the return-home policy calls b1 back:"
          + " it abandons the tour wherever it is and flies straight home, while b2 flies on.",
      List.of(
          new Step("Both drones take off and start their laps round the town",
              s -> happened(s, "b1", FlightEvent.Kind.TAKE_OFF)
                  && happened(s, "b2", FlightEvent.Kind.TAKE_OFF)),
          new Step("Far out on its second lap, b1's battery falls below 20 %: it warns",
              s -> happened(s, "b1", FlightEvent.Kind.LOW_BATTERY)),
          new Step("It abandons the tour and turns straight for home",
              s -> happened(s, "b1", FlightEvent.Kind.RETURN_HOME)),
          new Step("b1 lands safely on its pad, on the reserve it kept",
              s -> happened(s, "b1", FlightEvent.Kind.RETURN_HOME)
                  && count(s, "b1", FlightEvent.Kind.LANDED) >= 1
                  && drone(s, "b1").map(d -> !d.crashed()).orElse(false)),
          new Step("b2, fully charged, flies on with its tour",
              s -> count(s, "b1", FlightEvent.Kind.LANDED) >= 1
                  && drone(s, "b2").map(d -> d.active() && !d.crashed()).orElse(false)),
          Step.tryThis("Watch b1's card and tag: the battery turns amber, then RETURNING HOME"
              + " appears with a dashed line to its pad"),
          Step.tryThis("Switch Return home off on the Adjust card: b1 flies on past 20 % until its"
              + " battery runs flat, and it falls out of the sky")),
      "b1 warns at 20 % far from home, turns back and lands on its pad with its reserve; b2 flies"
          + " on. With return home off, b1 runs flat and falls.",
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
          Step.tryThis("Select a drone and double-click the ground beyond the red column: it flies"
              + " round the zone, the shorter way, instead of through it"),
          Step.tryThis("Double-click inside the red column: a point in the zone is refused")),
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

  /**
   * Whether a demonstration is flown by hand, with no end of its own: the window does not stop
   * it at a time limit, so the user's orders are never frozen mid-flight.
   *
   * <p>Example: {@code handFlown(FREE)} is {@code true}, {@code handFlown(DELIVERY)} is
   * {@code false}.
   *
   * @param demo the demonstration
   * @return {@code true} for Free flight and the empty world
   */
  public static boolean handFlown(Demonstration demo) {
    return demo == FREE || demo == EMPTY;
  }

  /** b1's battery on the tour, in Wh: its last fifth is enough to fly home from anywhere. */
  static final double TOUR_BATTERY = 8;
  /** How full b1's battery is when it sets off: half charged, so it runs low on the tour. */
  static final double TOUR_CHARGE = 0.5;
  /** How many times each drone flies its loop on the battery tour. */
  static final int TOUR_LAPS = 3;
  /** The height b1 tours and flies home at, in m. */
  static final double TOUR_HEIGHT = 18;
  /** Where b1 takes off and comes home to. */
  static final Vector3D B1_PAD = new Vector3D(0, 0, 0);
  /** Where b2 takes off and comes home to. */
  static final Vector3D B2_PAD = new Vector3D(4, 4, 0);
  /** b1's loop: over open ground south-west of the pads, then along Elm Street. */
  static final List<Vector3D> SOUTH_TOUR = List.of(new Vector3D(-30, -10, 0),
      new Vector3D(-30, -45, 0), new Vector3D(10, -40, 0), new Vector3D(10, -10, 0));
  /** b2's loop: over Oak Court, north-west of the pads. */
  static final List<Vector3D> NORTH_TOUR = List.of(new Vector3D(-26, 15, 0),
      new Vector3D(-26, 42, 0), new Vector3D(0, 42, 0), new Vector3D(4, 15, 0));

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
  static Delivery deliveryWith(double capacity) {
    return deliveryWith(capacity, DELIVERY_HOVER);
  }

  /** The delivery, with a battery of the given capacity in Wh and a hover of the given time. */
  static Delivery deliveryWith(double capacity, double hover) {
    return new Delivery(capacity, hover);
  }

  /**
   * The delivery's scenario: the drone flies from the depot to the shop, lands on its pad and
   * loads the parcel, flies above the house's doorstep, comes down to drop it, hovers, climbs and
   * flies back to the depot. A parcel too heavy for it is refused, and it flies home empty.
   */
  record Delivery(double capacity, double hover) implements Demonstration.Builder {

    @Override
    public Scenario build(long seed, Wind wind, SimulationClock clock) {
      return build(seed, wind, PARCEL, clock);
    }

    @Override
    public Scenario build(long seed, Wind wind, double parcel, SimulationClock clock) {
      Drone d1 = new DroneBuilder(DroneType.QUADCOPTER, "d1").position(DEPOT)
          .battery(capacity, DroneType.QUADCOPTER.fullThrottlePower()).build();
      double cruise = DELIVERY_SAFE_HEIGHT;
      Vector3D shop = DemoScenario.SHOP_PAD;
      Vector3D aboveShop = new Vector3D(shop.x(), shop.y(), cruise);
      Vector3D aboveDoor = new Vector3D(DOORSTEP.x(), DOORSTEP.y(), cruise);
      Vector3D aboveDepot = new Vector3D(DEPOT.x(), DEPOT.y(), cruise);
      double low = DELIVERY_HOME_HEIGHT;
      // a parcel too heavy to fly with stays at the shop, and the drone flies home empty
      List<MissionStep> emptyHome = List.of(new TakeOffStep(cruise), new GoToStep(aboveDepot),
          new LandStep());
      Pilot pilot = onMission(d1, new TakeOffStep(cruise), new GoToStep(aboveShop),
          new LandStep(), new PickUpPayloadStep(new Payload(parcel), emptyHome),
          new TakeOffStep(cruise), new GoToStep(aboveDoor),
          new GoToStep(new Vector3D(DOORSTEP.x(), DOORSTEP.y(), DROP_HEIGHT)),
          new DropPayloadStep(), new HoverStep(hover),
          new GoToStep(new Vector3D(DOORSTEP.x(), DOORSTEP.y(), low)),
          new GoToStep(new Vector3D(DEPOT.x(), DEPOT.y(), low)), new LandStep());
      return new Scenario(DemoScenario.forces(seed, wind, clock), List.of(pilot),
          DemoScenario.town(), DemoScenario.zones(), DELIVERY_HOME_HEIGHT);
    }

    @Override
    public Optional<Demonstration.Parcel> parcel() {
      return Optional.of(new Demonstration.Parcel(PARCEL, heaviestParcel()));
    }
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
    return tour(TOUR_CHARGE).build(seed, wind, clock);
  }

  /** The battery tour, with b1 setting off with its battery charged to the given level. */
  static Demonstration.Builder tour(double charge) {
    return (seed, wind, clock) -> {
      Drone small = new DroneBuilder(DroneType.QUADCOPTER, "b1").position(B1_PAD)
          .battery(TOUR_BATTERY, DroneType.QUADCOPTER.fullThrottlePower()).charge(charge)
          .build();
      List<Pilot> pilots = List.of(
          laps(small, TOUR_HEIGHT, SOUTH_TOUR),
          laps(quad("b2", B2_PAD), TOUR_HEIGHT + 4, NORTH_TOUR));
      return new Scenario(DemoScenario.forces(seed, wind, clock), pilots, DemoScenario.town(),
          DemoScenario.zones(), TOUR_HEIGHT);
    };
  }

  /** A drone that takes off and flies its loop {@link #TOUR_LAPS} times, then lands home. */
  private static Pilot laps(Drone drone, double height, List<Vector3D> corners) {
    Vector3D up = new Vector3D(0, 0, height);
    List<MissionStep> steps = new ArrayList<>();
    steps.add(new TakeOffStep(height));
    for (int lap = 0; lap < TOUR_LAPS; lap++) {
      for (Vector3D corner : corners) {
        steps.add(new GoToStep(corner.add(up)));
      }
    }
    steps.add(new GoToStep(drone.getPosition().add(up)));
    steps.add(new LandStep());
    return Pilot.onMission(drone, new MissionPlan(steps));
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
