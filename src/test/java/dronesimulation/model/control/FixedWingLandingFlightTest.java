package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.GustyWind;
import dronesimulation.model.physics.NoWind;
import dronesimulation.model.physics.StepClock;
import dronesimulation.model.physics.WindField;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Whole landings with {@link FixedWingLandingController} on the real engine, in calm air and in
 * gusty head- and crosswinds, and a plane's return home: circling over home, then landing.
 */
public class FixedWingLandingFlightTest {

  private static final Vector3D EAST = new Vector3D(1, 0, 0);
  private static final double MAX_ANGLE = 0.8 * Math.toRadians(14);

  /** The last moment the plane was in the air. */
  private static PlaneFlight.Sample lastInTheAir(List<PlaneFlight.Sample> flight) {
    return flight.stream().filter(PlaneFlight.Sample::active).reduce((a, b) -> b).orElseThrow();
  }

  private static double miss(TestPlane plane, Vector3D touchdown) {
    return Math.hypot(plane.getPosition().x() - touchdown.x(),
        plane.getPosition().y() - touchdown.y());
  }

  /**
   * The commanded angle is capped at this limit, so this only fails if the controller's air data
   * and the engine's wind disagree: it checks the wiring.
   */
  private static void assertNeverNearTheStall(List<PlaneFlight.Sample> flight) {
    for (PlaneFlight.Sample sample : flight) {
      if (sample.active()) {
        assertTrue(sample.angleOfAttack() <= MAX_ANGLE + 1e-9, "at " + sample.time());
      }
    }
  }

  @Test
  public void fromCirclingOverHomeItLandsGentlyOnThePoint() {
    FixedWingLandingController controller = new FixedWingLandingController(Vector3D.ZERO, EAST);
    TestPlane plane = new TestPlane(new Vector3D(40, 0, 30))
        .flying(new Vector3D(40, 0, 30), new Vector3D(0, 15, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 200);

    assertTrue(plane.isLanded(), plane.getState().name());
    assertTrue(controller.hasArrived(plane));
    assertEquals(-0.96, lastInTheAir(flight).velocity().z(), 0.1, "touchdown sink, m/s");
    assertTrue(miss(plane, Vector3D.ZERO) < 3, "1.5 m past the point, measured");
    assertTrue(lastInTheAir(flight).time() < 40, "29.3 s, measured");
    assertNeverNearTheStall(flight);
  }

  @Test
  public void fromFarAwayItFindsTheLineAndLands() {
    Vector3D touchdown = new Vector3D(100, 50, 0);
    FixedWingLandingController controller =
        new FixedWingLandingController(touchdown, new Vector3D(0, 1, 0));
    TestPlane plane = new TestPlane(new Vector3D(600, 300, 60))
        .flying(new Vector3D(600, 300, 60), new Vector3D(-15, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 300);

    assertTrue(controller.hasArrived(plane));
    assertTrue(miss(plane, touchdown) < 3);
    assertTrue(lastInTheAir(flight).velocity().z() > -1.2);
  }

  @Test
  public void inGustyHeadAndCrosswindsItLandsEveryTime() {
    for (Vector3D base : new Vector3D[] {
        new Vector3D(-5, 0, 0), new Vector3D(0, 5, 0), new Vector3D(-8, 0, 0)}) {
      for (long seed = 1; seed <= 8; seed++) {
        StepClock clock = new StepClock();
        WindField wind = new GustyWind(base, 1.5, 0.5, 2, seed, clock);
        FixedWingLandingController controller = new FixedWingLandingController(Vector3D.ZERO,
            EAST, FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
        TestPlane plane = new TestPlane(new Vector3D(60, 0, 30))
            .flying(new Vector3D(60, 0, 30), new Vector3D(0, 15, 0).add(base));

        List<PlaneFlight.Sample> flight = PlaneFlight.fly(controller, plane, wind, clock, 300);

        String run = base + " seed " + seed;
        assertTrue(plane.isLanded(), run + ": " + plane.getState().name());
        assertTrue(miss(plane, Vector3D.ZERO) < 6, run + ": 5.15 m at worst, measured");
        assertTrue(lastInTheAir(flight).velocity().z() > -1.3, run + ": 1.02 m/s at worst");
        assertNeverNearTheStall(flight);
      }
    }
  }

  @Test
  public void aPlaneSentHomeCirclesThereThenLandsIntoTheWind() {
    // circling 300 m away in a gusty 5 m/s east wind; home is the origin
    StepClock clock = new StepClock();
    WindField wind = new GustyWind(new Vector3D(-5, 0, 0), 1.5, 0.5, 2, 3, clock);
    AirData air = new AirData(PlaneFlight.AIR, wind);
    TestPlane plane = new TestPlane(new Vector3D(340, 0, 30))
        .flying(new Vector3D(340, 0, 30), new Vector3D(-5, 15, 0));

    // return home: circle over it, the fixed-wing way to hover
    FixedWingController home = new FixedWingController(new Vector3D(0, 0, 30), 63,
        FixedWingGains.DEFAULT, air);
    PlaneFlight.fly(home, plane, wind, clock, 90);
    assertTrue(home.hasArrived(plane), "circling over home");

    // then land into the wind
    FixedWingLandingController landing =
        new FixedWingLandingController(Vector3D.ZERO, EAST, FixedWingGains.DEFAULT, air);
    List<PlaneFlight.Sample> flight = PlaneFlight.fly(landing, plane, wind, clock, 200);

    assertTrue(landing.hasArrived(plane), "landed 2.7 m from home, measured");
    assertTrue(lastInTheAir(flight).velocity().z() > -1.2);
  }

  @Test
  public void inStrongGustsWithAHeadOrTailwindItStillLands() {
    // 3 m/s gusts, twice the usual: at the capped angle the inner loop goes to full throttle, so
    // a sinking turn onto final cannot become a crash
    for (Vector3D base : new Vector3D[] {new Vector3D(-5, 0, 0), new Vector3D(5, 0, 0)}) {
      for (long seed = 1; seed <= 20; seed++) {
        StepClock clock = new StepClock();
        WindField wind = new GustyWind(base, 3, 1, 2, seed, clock);
        FixedWingLandingController controller = new FixedWingLandingController(Vector3D.ZERO,
            EAST, FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
        TestPlane plane = new TestPlane(new Vector3D(60, 0, 30))
            .flying(new Vector3D(60, 0, 30), new Vector3D(0, 15, 0).add(base));

        List<PlaneFlight.Sample> flight = PlaneFlight.fly(controller, plane, wind, clock, 300);

        String run = base + " seed " + seed;
        assertTrue(plane.isLanded(), run + ": " + plane.getState().name());
        assertTrue(miss(plane, Vector3D.ZERO) < 12, run + ": 10.6 m at worst, measured");
        assertTrue(lastInTheAir(flight).velocity().z() > -2, run + ": 1.68 m/s at worst");
      }
    }
  }

  @Test
  public void arrivingHighItCirclesDownAndLandsOnThePoint() {
    // 100 m up and 300 m out: starting final at once it would land about 500 m long
    FixedWingLandingController controller = new FixedWingLandingController(Vector3D.ZERO, EAST);
    TestPlane plane = new TestPlane(new Vector3D(-300, 0, 100))
        .flying(new Vector3D(-300, 0, 100), new Vector3D(15, 0, 0));
    StepClock clock = new StepClock();

    // it keeps approaching, near the approach point, until it is low enough for final
    double time = 0;
    while (controller.phase().orElse(FixedWingLandingController.Phase.APPROACH)
        == FixedWingLandingController.Phase.APPROACH) {
      PlaneFlight.fly(controller, plane, NoWind.INSTANCE, clock, 0.1);
      time += 0.1;
      assertTrue(time < 120, "still approaching after 120 s");
    }
    Vector3D atFinal = plane.getPosition();
    assertTrue(atFinal.z() <= 19.1, "at most 5 m above the 14 m approach height: " + atFinal);
    assertTrue(Math.hypot(atFinal.x() + 200, atFinal.y()) <= 52, "near the approach point");
    assertTrue(time > 27, "81 m down at 3 m/s at most takes 27 s: it circled for " + time);

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, clock, 200);
    assertTrue(controller.hasArrived(plane), "1.2 m past the point, measured");
    assertTrue(miss(plane, Vector3D.ZERO) < 3);
    assertTrue(lastInTheAir(flight).velocity().z() > -1.2);
    assertNeverNearTheStall(flight);
  }

  @Test
  public void onTheLineButTooHighItGoesRoundFirst() {
    // on the line 30 m before touchdown, but at 14 m, 11.9 m above the glide path: going
    // straight on it would land about 90 m long, so it flies to the approach point first
    FixedWingLandingController controller = new FixedWingLandingController(Vector3D.ZERO, EAST);
    TestPlane plane = new TestPlane(new Vector3D(-30, 0, 14))
        .flying(new Vector3D(-30, 0, 14), new Vector3D(15, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 300);

    double westmost = flight.stream().mapToDouble(s -> s.position().x()).min().orElseThrow();
    assertTrue(westmost < -150, "went back toward the approach point at -200: " + westmost);
    assertTrue(controller.hasArrived(plane), "lands on the point");
    assertTrue(miss(plane, Vector3D.ZERO) < 3);
    assertTrue(lastInTheAir(flight).velocity().z() > -1.2);
  }

  @Test
  public void aPlaneStillTakingOffNeverComesDown() {
    // launched toward a landing 400 m ahead, and nobody ends its take-off
    FixedWingLandingController controller =
        new FixedWingLandingController(new Vector3D(400, 0, 0), EAST);
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 1.5));
    plane.launch(new Vector3D(15.5, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 120, false);

    assertTrue(plane.isTakingOff() && plane.isActive());
    for (PlaneFlight.Sample sample : flight) {
      if (sample.time() > 20) {
        // past the point it goes around: 14 m on the approach, 16.2 m on final, measured
        assertTrue(sample.position().z() > 14 && sample.position().z() < 16.3,
            "between the approach height and its hold: " + sample);
        // at most 168 m from here, measured; without the go-around it flies on for kilometres
        assertTrue(sample.distanceFrom(new Vector3D(400, 0, 0)) <= 200,
            "it stays near the field: " + sample);
      }
    }
  }

  @Test
  public void startingFinalHighInATailwindItGoesAroundAndLandsOnThePoint() {
    // 4.9 m above the glide path in an 8 m/s tailwind: without a go-around it lands 47 m long
    ConstantWind wind = new ConstantWind(new Vector3D(8, 0, 0));
    FixedWingLandingController controller = new FixedWingLandingController(Vector3D.ZERO, EAST,
        FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
    Vector3D start = new Vector3D(-140, 0, 0.07 * 140 + 4.9);
    TestPlane plane = new TestPlane(start).flying(start, new Vector3D(23, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, wind, new StepClock(), 120);

    assertTrue(flight.stream().anyMatch(s -> s.position().x() > 10 && s.active()),
        "it passed the point still flying");
    assertTrue(plane.isLanded(), plane.getState().name());
    assertTrue(controller.hasArrived(plane),
        "1.8 m past the point, measured: " + plane.getPosition());
    assertTrue(lastInTheAir(flight).velocity().z() > -2, "1.57 m/s, measured");
  }

  @Test
  public void aPlaneWhoseTakeOffEndsAtItsLaunchHeightThenLands() {
    // the same, but its take-off ends at 15 m, as a take-off step would end it
    FixedWingLandingController controller =
        new FixedWingLandingController(new Vector3D(400, 0, 0), EAST);
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 1.5));
    plane.launch(new Vector3D(15.5, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 120);

    assertTrue(controller.hasArrived(plane), "1.5 m past the point, measured");
    assertTrue(lastInTheAir(flight).velocity().z() > -1.2);
  }
}
