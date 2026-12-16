package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.Demonstration.Step;
import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.missions.DropPayloadStep;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.StepClock;
import dronesimulation.model.world.NoFlyZone;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link Demonstrations} and {@link Demonstration}. */
public class DemonstrationsTest {

  /** Runs a demonstration until every checkable step has happened, or gives up at 120 s. */
  private static WorldSnapshot runToTheEnd(Demonstration demo) {
    SimulationEngine engine = new SimulationEngine(demo.factory(demo.seed(), demo.wind()));
    for (int step = 0; step < 12_000; step++) {
      engine.step();
      if (step % 50 == 0 && demo.finished(engine.snapshot())) {
        return engine.snapshot();
      }
    }
    return engine.snapshot();
  }

  @Test
  public void everyDemonstrationReachesItsOutcome() {
    for (Demonstration demo : Demonstrations.ALL) {
      if (demo == Demonstrations.EMPTY) {
        continue; // it waits for the user: see theUseCaseCanBeFlownInTheEmptyWorld
      }
      WorldSnapshot end = runToTheEnd(demo);
      List<Boolean> progress = demo.progress(end);
      for (int i = 0; i < progress.size(); i++) {
        assertTrue(progress.get(i) == null || progress.get(i),
            demo.title() + ", step " + (i + 1) + ": " + demo.steps().get(i).text());
      }
      assertTrue(demo.finished(end), demo.title());
    }
  }

  @Test
  public void theWindDronesFlyTheirLoopsAndLandEvenInAStorm() {
    for (long seed : new long[] {42, 7}) {
      Demonstration demo = Demonstrations.WIND;
      SimulationEngine engine = new SimulationEngine(demo.factory(seed, DemoScenario.MAX_WIND));
      for (int step = 0; step < 12_000 && !demo.finished(engine.snapshot()); step++) {
        engine.step();
      }
      WorldSnapshot end = engine.snapshot();
      assertTrue(demo.finished(end), "seed " + seed + ": " + demo.progress(end));
      assertTrue(end.drones().stream().noneMatch(DroneSnapshot::crashed), "seed " + seed);
    }
  }

  @Test
  public void inTheWindDemoAnotherSeedGivesAnotherFlight() {
    SimulationEngine one = new SimulationEngine(Demonstrations.WIND.factory(42, 7));
    SimulationEngine two = new SimulationEngine(Demonstrations.WIND.factory(7, 7));
    for (int step = 0; step < 2_000; step++) {
      one.step();
      two.step();
    }
    assertFalse(one.snapshot().drones().get(0).position()
        .equals(two.snapshot().drones().get(0).position()));
  }

  /** The strongest wind the delivery still makes it through, in m/s: Strong on the card. */
  private static final double STRONG_WIND = 8;

  @Test
  public void theHalfChargedDroneIsCalledHomeFromFarOutOnItsTourAndLandsSafely() {
    Demonstration demo = Demonstrations.BATTERY;
    SimulationEngine engine = new SimulationEngine(demo.factory(demo.seed(), demo.wind()));
    assertEquals(Demonstrations.TOUR_CHARGE, engine.snapshot().drones().get(0).batteryLevel(),
        1e-12);
    double lowAt = Double.NaN;
    double farthest = 0;
    for (int step = 0; step < 15_000 && !demo.outcomeReached(engine.snapshot()); step++) {
      engine.step();
      WorldSnapshot now = engine.snapshot();
      DroneSnapshot b1 = now.drones().get(0);
      if (Double.isNaN(lowAt) && b1.batteryLevel() < 0.2) {
        lowAt = now.time();
        farthest = b1.position().subtract(b1.home()).magnitude();
      }
    }
    WorldSnapshot end = engine.snapshot();
    assertTrue(demo.outcomeReached(end), demo.progress(end).toString());
    assertTrue(lowAt > 40 && lowAt < 75, "low at " + lowAt);
    assertTrue(farthest > 35, "it runs low far from home: " + farthest + " m");
    DroneSnapshot b1 = end.drones().get(0);
    assertEquals("LANDED", b1.state());
    assertTrue(b1.position().subtract(Demonstrations.B1_PAD).magnitude() < 1.5);
    assertTrue(b1.batteryLevel() > 0, "it lands on its reserve");
    assertTrue(end.drones().get(1).active(), "b2 is still touring");
  }

  @Test
  public void withoutReturnHomeTheHalfChargedDroneFliesOnUntilItFalls() {
    Demonstration demo = Demonstrations.BATTERY;
    SimulationEngine engine = new SimulationEngine(
        ReturnHome.set(demo.factory(demo.seed(), demo.wind()), false));
    for (int step = 0; step < 12_000 && !engine.snapshot().drones().get(0).crashed(); step++) {
      engine.step();
    }
    List<FlightEvent.Kind> kinds = engine.snapshot().events().stream()
        .filter(e -> e.droneId().equals("b1")).map(FlightEvent::kind).toList();
    assertTrue(kinds.contains(FlightEvent.Kind.LOW_BATTERY), kinds.toString());
    assertFalse(kinds.contains(FlightEvent.Kind.RETURN_HOME));
    assertTrue(kinds.contains(FlightEvent.Kind.BATTERY_DEPLETED));
    assertTrue(engine.snapshot().drones().get(0).crashed());
  }

  @Test
  public void aStormDrainsTheBatteryBeforeTheDoorAndTheDroneFallsShortOfHome() {
    for (Compass from : List.of(Compass.WEST, Compass.EAST, Compass.NORTH)) {
      Wind storm = Demonstrations.DELIVERY_WIND.withSpeed(DemoScenario.MAX_WIND).withFrom(from);
      Demonstration demo = Demonstrations.DELIVERY;
      SimulationEngine engine = new SimulationEngine(demo.factory(demo.seed(), storm));
      for (int step = 0; step < 12_000 && !demo.finished(engine.snapshot()); step++) {
        engine.step();
      }
      WorldSnapshot end = engine.snapshot();
      List<FlightEvent.Kind> kinds = end.events().stream().map(FlightEvent::kind).toList();
      assertTrue(kinds.contains(FlightEvent.Kind.RETURN_HOME), from + ": " + kinds);
      assertFalse(kinds.contains(FlightEvent.Kind.PAYLOAD_DROPPED), from + ": " + kinds);
      assertEquals(List.of(), end.parcels());
      assertTrue(end.drones().get(0).crashed(), from + ": the battery runs flat on the way");
      assertFalse(demo.outcomeReached(end));
    }
  }

  @Test
  public void theDeliveryDropsItsParcelAndComesHomeOnLowBatteryInAnyWind() {
    Wind usual = Demonstrations.DELIVERY_WIND;
    for (Wind wind : List.of(Wind.CALM, usual, usual.withSpeed(STRONG_WIND),
        usual.withFrom(Compass.EAST), usual.withFrom(Compass.NORTH),
        usual.withFrom(Compass.SOUTH_EAST).withGusts(Wind.Gusts.STRONG))) {
      Demonstration demo = Demonstrations.DELIVERY;
      SimulationEngine engine = new SimulationEngine(demo.factory(demo.seed(), wind));
      double before = engine.snapshot().drones().get(0).mass();
      for (int step = 0; step < 12_000 && !demo.finished(engine.snapshot()); step++) {
        engine.step();
      }
      WorldSnapshot end = engine.snapshot();
      DroneSnapshot d1 = end.drones().get(0);
      assertTrue(demo.finished(end), "wind " + wind + ": " + demo.progress(end));
      assertEquals(before, d1.mass(), 1e-9, "the parcel is delivered, not carried home");
      assertEquals(0, d1.payload());
      assertEquals(1, end.parcels().size());
      assertTrue(end.parcels().get(0).subtract(Demonstrations.DOORSTEP).magnitude() < 1.5,
          "wind " + wind + ": the parcel is at " + end.parcels().get(0));
      assertEquals("LANDED", d1.state(), "wind " + wind);
      assertEquals(Demonstrations.DEPOT, d1.home());
      assertTrue(d1.position().subtract(d1.home()).magnitude() < 1.5, "landed at " + d1.position());
      List<FlightEvent.Kind> kinds = end.events().stream().map(FlightEvent::kind).toList();
      int low = kinds.indexOf(FlightEvent.Kind.LOW_BATTERY);
      assertTrue(kinds.indexOf(FlightEvent.Kind.PAYLOAD_DROPPED) < low, kinds.toString());
      assertEquals(FlightEvent.Kind.RETURN_HOME, kinds.get(low + 1), kinds.toString());
    }
  }

  @Test
  public void stepsTickOffInOrder() {
    for (Demonstration demo : Demonstrations.ALL) {
      SimulationEngine engine = new SimulationEngine(demo.factory(demo.seed(), demo.wind()));
      for (int step = 0; step < 12_000 && !demo.finished(engine.snapshot()); step++) {
        engine.step();
        if (step % 25 == 0) {
          List<Boolean> progress = demo.progress(engine.snapshot());
          boolean open = false;
          for (Boolean done : progress) {
            if (Boolean.FALSE.equals(done)) {
              open = true;
            } else if (Boolean.TRUE.equals(done)) {
              assertFalse(open, demo.title() + " ticked a step after an open one: " + progress);
            }
          }
        }
      }
    }
  }

  @Test
  public void noStepIsDoneAtTheStart() {
    for (Demonstration demo : Demonstrations.ALL) {
      WorldSnapshot start =
          new SimulationEngine(demo.factory(demo.seed(), demo.wind())).snapshot();
      assertFalse(demo.progress(start).contains(Boolean.TRUE), demo.title());
    }
  }

  @Test
  public void theMissionDronesLandBackOnTheirPads() {
    WorldSnapshot end = runToTheEnd(Demonstrations.MISSION);
    for (DroneSnapshot d : end.drones()) {
      assertEquals("LANDED", d.state(), d.id());
      assertTrue(d.position().subtract(d.home()).magnitude() < 1.5, d.id() + " at " + d.position());
    }
  }

  @Test
  public void inTheZoneDemoNeitherDroneEntersTheZone() {
    WorldSnapshot end = runToTheEnd(Demonstrations.ZONES);
    assertTrue(end.events().stream().noneMatch(e -> e.kind() == FlightEvent.Kind.ZONE_ENTERED));
    for (DroneSnapshot d : end.drones()) {
      assertEquals("LANDED", d.state(), d.id());
      assertTrue(d.position().x() > 32, d.id() + " landed at " + d.position());
    }
  }

  @Test
  public void theRouteRoundTheZoneKeepsItsMarginAllTheWay() {
    NoFlyZone zone = DemoScenario.zones().get(0);
    List<Vector3D> route = Demonstrations.roundTheNorth(zone, Demonstrations.ZONE_MARGIN, 15);
    assertEquals(Demonstrations.DETOUR_POINTS, route.size());
    assertTrue(route.get(0).x() < zone.centreX() && route.getLast().x() > zone.centreX());
    for (int i = 1; i < route.size(); i++) {
      for (double t = 0; t <= 1; t += 0.05) {
        Vector3D p = route.get(i - 1).add(route.get(i).subtract(route.get(i - 1)).scale(t));
        double distance = Math.hypot(p.x() - zone.centreX(), p.y() - zone.centreY());
        assertTrue(distance >= zone.radius() + Demonstrations.ZONE_MARGIN - 1e-9, "at " + p);
      }
    }
  }

  @Test
  public void eachDemonstrationRunsTheSameEveryTime() {
    for (Demonstration demo : Demonstrations.ALL) {
      SimulationEngine a = new SimulationEngine(demo.factory(7, 5));
      SimulationEngine b = new SimulationEngine(demo.factory(7, 5));
      for (int i = 0; i < 500; i++) {
        a.step();
        b.step();
      }
      assertEquals(a.snapshot(), b.snapshot(), demo.title());
    }
  }

  @Test
  public void suggestionsCannotBeChecked() {
    Step tryIt = Step.tryThis("Press restart");
    assertFalse(tryIt.checkable());
    WorldSnapshot empty = new WorldSnapshot(0, 0, false, 1, List.of(), List.of());
    Demonstration onlyTry = new Demonstration("t", "p", List.of(tryIt), "o", Wind.CALM, 1,
        (seed, wind, clock) -> new Scenario(List.of(), List.of()));
    assertNull(onlyTry.progress(empty).get(0));
    assertTrue(onlyTry.finished(empty), "nothing to wait for");
  }

  @Test
  public void rejectsInvalidDemonstrations() {
    Demonstration.Builder none = (seed, wind, clock) -> new Scenario(List.of(), List.of());
    List<Step> one = List.of(Step.tryThis("x"));
    assertThrows(IllegalArgumentException.class, () -> new Step(" ", null));
    assertThrows(NullPointerException.class, () -> new Step(null, null));
    assertThrows(IllegalArgumentException.class,
        () -> new Demonstration("t", "p", List.of(), "o", Wind.CALM, 1, none));
    assertThrows(IllegalArgumentException.class,
        () -> new Demonstration(" ", "p", one, "o", Wind.CALM, 1, none));
    assertThrows(NullPointerException.class,
        () -> new Demonstration("t", "p", one, "o", null, 1, none));
    assertThrows(NullPointerException.class,
        () -> new Demonstration("t", "p", one, "o", Wind.CALM, 1, null));
    assertThrows(IllegalArgumentException.class,
        () -> new Demonstration("t", "p", one, "o", Wind.CALM, 1, none).factory(1, 99));
    assertThrows(NullPointerException.class,
        () -> new Demonstration("t", "p", one, "o", Wind.CALM, 1, none).progress(null));
  }

  @Test
  public void theRouteRoundTheZoneStaysOnItsNorthSide() {
    NoFlyZone zone = DemoScenario.zones().get(0);
    List<Vector3D> route = Demonstrations.roundTheNorth(zone, Demonstrations.ZONE_MARGIN, 15);
    assertTrue(route.stream().allMatch(p -> p.y() >= zone.centreY() - 1e-9), route.toString());
  }

  @Test
  public void theMiddleOfTheRouteIsDueNorthOfTheZone() {
    NoFlyZone zone = DemoScenario.zones().get(0);
    List<Vector3D> route = Demonstrations.roundTheNorth(zone, Demonstrations.ZONE_MARGIN, 15);
    assertEquals(zone.centreX(), route.get(route.size() / 2).x(), 1e-9);
  }

  @Test
  public void theDeliveryReachesItsOutcomeOnlyOnceTheDroneIsBackAtTheDepot() {
    SimulationEngine engine = new SimulationEngine(Demonstrations.DELIVERY.factory(
        Demonstrations.DELIVERY.seed(), Demonstrations.DELIVERY.wind()));
    while (!Demonstrations.DELIVERY.outcomeReached(engine.snapshot())
        && engine.snapshot().time() < 120) {
      engine.step();
    }
    assertEquals(87.3, engine.snapshot().time(), 1.0);
  }

  @Test
  public void theEmptyWorldHasOnlyTheGroundAndSendsDronesHome() {
    Scenario scenario = Demonstrations.EMPTY.factory(1, Wind.CALM).apply(new StepClock());
    assertEquals(List.of(), scenario.pilots());
    assertEquals(List.of(), scenario.obstacles());
    assertEquals(List.of(), scenario.zones());
    assertEquals(ReturnHome.DEFAULT_HEIGHT, scenario.returnHomeHeight(), 0);
    WorldSnapshot start = new SimulationEngine(Demonstrations.EMPTY.factory(1, Wind.CALM))
        .snapshot();
    assertEquals(Arrays.asList(false, null, null, false, false, false, null),
        Demonstrations.EMPTY.progress(start));
  }

  @Test
  public void theUseCaseCanBeFlownInTheEmptyWorld() {
    // what the user does: add a quadcopter with a 0.5 kg parcel, set the wind, fly the mission
    Demonstration demo = Demonstrations.EMPTY;
    FleetEdits fleet = FleetEdits.NONE.add(
        new FleetEdits.Added(DroneType.QUADCOPTER, "u1", 0, 0, Demonstrations.PARCEL));
    SimulationEngine engine = new SimulationEngine(
        fleet.apply(demo.factory(demo.seed(), Demonstrations.DELIVERY_WIND)));
    assertEquals(Arrays.asList(true, null, null, false, false, false, null),
        demo.progress(engine.snapshot()));
    engine.flyMission("u1", new MissionPlan(List.of(new TakeOffStep(15),
        new GoToStep(new Vector3D(-30, -20, 15)), new GoToStep(new Vector3D(10, -15, 15)),
        new DropPayloadStep(), new HoverStep(10), new GoToStep(new Vector3D(0, 0, 15)),
        new LandStep())));
    for (int step = 0; step < 12_000 && !demo.finished(engine.snapshot()); step++) {
      engine.step();
    }
    WorldSnapshot end = engine.snapshot();
    assertTrue(demo.finished(end), demo.progress(end).toString());
    assertTrue(demo.outcomeReached(end));
    DroneSnapshot u1 = end.drones().get(0);
    assertEquals(DroneType.QUADCOPTER.mass(), u1.mass(), 1e-9);
    assertEquals("LANDED", u1.state());
    assertTrue(u1.position().subtract(u1.home()).magnitude() < 1.5, u1.position().toString());
  }

  @Test
  public void theOutcomeIsReachedOnlyWhenThereIsAStepToCheckAndAllAreDone() {
    assertTrue(Demonstration.outcomeReached(Arrays.asList(true, null, true)));
    assertFalse(Demonstration.outcomeReached(Arrays.asList(true, false, null)));
    assertFalse(Demonstration.outcomeReached(Arrays.asList(null, null)));
    assertFalse(Demonstration.outcomeReached(List.of()));
    assertThrows(NullPointerException.class, () -> Demonstration.outcomeReached(
        (List<Boolean>) null));
  }

  @Test
  public void freeFlightNeverReachesAnOutcomeByItself() {
    SimulationEngine engine = new SimulationEngine(Demonstrations.FREE.factory(
        Demonstrations.FREE.seed(), Demonstrations.FREE.wind()));
    for (int step = 0; step < 1_000; step++) {
      engine.step();
    }
    assertTrue(Demonstrations.FREE.finished(engine.snapshot()));
    assertFalse(Demonstrations.FREE.outcomeReached(engine.snapshot()));
  }

  /** Runs the delivery with a parcel of the given weight until the drone is down for good. */
  private static WorldSnapshot deliver(double parcel) {
    Demonstration demo = Demonstrations.DELIVERY;
    SimulationEngine engine = new SimulationEngine(demo.factory(demo.seed(), demo.wind(), parcel));
    for (int step = 0; step < 15_000 && !engine.report().finished(); step++) {
      engine.step();
    }
    return engine.snapshot();
  }

  private static double timeOf(WorldSnapshot s, FlightEvent.Kind kind) {
    return s.events().stream().filter(e -> e.kind() == kind).findFirst().orElseThrow().time();
  }

  @Test
  public void theDeliveryLetsTheUserWeighTheParcelUpToWhatTheQuadCanLift() {
    Demonstration.Parcel parcel = Demonstrations.DELIVERY.parcel().orElseThrow();
    assertEquals(Demonstrations.PARCEL, parcel.usual());
    assertEquals(0.8 * 30 / 9.81 - 1.5, parcel.heaviest(), 1e-9);
    assertEquals(parcel.heaviest(), Demonstrations.heaviestParcel());
    for (Demonstration demo : Demonstrations.ALL) {
      assertEquals(demo == Demonstrations.DELIVERY, demo.parcel().isPresent(), demo.title());
    }
  }

  @Test
  public void theDeliveryStartsAtTheDepotWithNothingOnBoard() {
    Scenario scenario = Demonstrations.DELIVERY.factory(1, Wind.CALM, 0.7)
        .apply(new StepClock());
    DroneSnapshot d1 = new SimulationEngine(clock -> scenario).snapshot().drones().get(0);
    assertEquals(Demonstrations.DEPOT, d1.position());
    assertEquals(0, d1.payload());
    assertEquals(DroneType.QUADCOPTER.mass(), d1.mass(), 1e-12);
  }

  @Test
  public void aHeavierParcelRunsTheBatteryLowSooner() {
    WorldSnapshot light = deliver(0.2);
    WorldSnapshot usual = deliver(Demonstrations.PARCEL);
    WorldSnapshot heavy = deliver(0.6);
    WorldSnapshot tooHeavy = deliver(0.7);
    double lightLow = timeOf(light, FlightEvent.Kind.LOW_BATTERY);
    double usualLow = timeOf(usual, FlightEvent.Kind.LOW_BATTERY);
    double heavyLow = timeOf(heavy, FlightEvent.Kind.LOW_BATTERY);
    assertTrue(heavyLow < usualLow && usualLow < lightLow,
        heavyLow + " < " + usualLow + " < " + lightLow);
    for (WorldSnapshot end : List.of(light, usual, heavy)) {
      assertEquals(1, end.parcels().size(), "the parcel is delivered");
      assertEquals("LANDED", end.drones().get(0).state());
    }
    // at 0.7 kg the battery runs low before the door, and its last 20 % cannot carry the
    // parcel home: it runs flat and the drone falls
    assertTrue(timeOf(tooHeavy, FlightEvent.Kind.LOW_BATTERY) < heavyLow);
    assertTrue(timeOf(tooHeavy, FlightEvent.Kind.BATTERY_DEPLETED) > 0);
    assertEquals(List.of(), tooHeavy.parcels());
    assertTrue(tooHeavy.drones().get(0).crashed());
  }

  @Test
  public void aParcelTooHeavyIsLeftAtTheShopAndTheDroneFliesHomeEmpty() {
    WorldSnapshot end = deliver(1.5);
    List<FlightEvent.Kind> kinds = end.events().stream().map(FlightEvent::kind).toList();
    assertTrue(kinds.contains(FlightEvent.Kind.PAYLOAD_REFUSED), kinds.toString());
    assertFalse(kinds.contains(FlightEvent.Kind.PAYLOAD_PICKED_UP));
    assertFalse(kinds.contains(FlightEvent.Kind.PAYLOAD_DROPPED));
    assertEquals(List.of(), end.parcels());
    DroneSnapshot d1 = end.drones().get(0);
    assertEquals("LANDED", d1.state());
    assertTrue(d1.position().subtract(Demonstrations.DEPOT).magnitude() < 1.5,
        "landed at " + d1.position());
    String why = end.events().stream().filter(e -> e.kind() == FlightEvent.Kind.PAYLOAD_REFUSED)
        .findFirst().orElseThrow().detail();
    assertTrue(why.startsWith("1.50 kg is too heavy"), why);
    assertFalse(Demonstrations.DELIVERY.outcomeReached(end));
  }

  @Test
  public void theDeliveryLandsAtTheShopBeforeLoading() {
    WorldSnapshot end = deliver(Demonstrations.PARCEL);
    double landed = timeOf(end, FlightEvent.Kind.LANDED);
    double loaded = timeOf(end, FlightEvent.Kind.PAYLOAD_PICKED_UP);
    assertTrue(landed <= loaded, landed + " then " + loaded);
    // the first take-off after the loading is from the shop's pad
    double shopX = DemoScenario.SHOP_PAD.x();
    assertTrue(Math.abs(shopX) > 50, "the shop is across town from the depot");
  }

  @Test
  public void aDemonstrationWithoutAParcelIgnoresTheWeight() {
    Scenario plain = Demonstrations.MISSION.factory(1, Wind.CALM).apply(new StepClock());
    Scenario weighed = Demonstrations.MISSION.factory(1, Wind.CALM, 2).apply(new StepClock());
    assertEquals(plain.pilots().size(), weighed.pilots().size());
    assertEquals(plain.obstacles(), weighed.obstacles());
    assertThrows(NullPointerException.class,
        () -> Demonstrations.MISSION.factory(1, null, 2));
  }

  @Test
  public void aParcelNeedsPositiveFiniteWeights() {
    assertEquals(0.5, new Demonstration.Parcel(0.5, 1).usual());
    assertThrows(IllegalArgumentException.class, () -> new Demonstration.Parcel(0, 1));
    assertThrows(IllegalArgumentException.class, () -> new Demonstration.Parcel(1, -1));
    assertThrows(IllegalArgumentException.class, () -> new Demonstration.Parcel(Double.NaN, 1));
    assertThrows(IllegalArgumentException.class,
        () -> new Demonstration.Parcel(1, Double.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class,
        () -> new Demonstration.Parcel(Double.POSITIVE_INFINITY, 1));
  }

  @Test
  public void onlyFreeFlightAndTheEmptyWorldAreFlownByHand() {
    for (Demonstration demo : Demonstrations.ALL) {
      assertEquals(demo == Demonstrations.FREE || demo == Demonstrations.EMPTY,
          Demonstrations.handFlown(demo), demo.title());
    }
  }
}
