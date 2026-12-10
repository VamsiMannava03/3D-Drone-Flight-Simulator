package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Battery;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.GustyWind;
import dronesimulation.model.physics.NoWind;
import dronesimulation.model.physics.StepClock;
import dronesimulation.model.physics.WindField;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Whole flights of {@link FixedWingController} on the real engine: launch, climb-out, flying to
 * the circle and around it, in calm air, gusts and strong wind, and what goes wrong without air
 * data, after a downwind launch and with an empty battery.
 */
public class FixedWingFlightTest {

  private static final Vector3D CENTRE = new Vector3D(300, 0, 30);
  private static final double MAX_ANGLE = 0.8 * Math.toRadians(14);

  private static TestPlane launched(Vector3D velocity) {
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 1.5));
    plane.launch(velocity);
    return plane;
  }

  /** A launch at 15.5 m/s of airspeed into a wind. */
  private static Vector3D intoTheWind(Vector3D wind) {
    Vector3D upwind = new Vector3D(-wind.x(), -wind.y(), 0).normalize();
    return upwind.scale(15.5).add(new Vector3D(wind.x(), wind.y(), 0));
  }

  /** The radius for a wind and its gusts: 15 percent over the smallest circle for both. */
  private static double radiusFor(double wind, double gusts) {
    return Math.ceil(1.15 * FixedWingGains.DEFAULT.minimumRadius(wind + 2 * gusts));
  }

  private static double firstArrival(FixedWingController controller,
      List<PlaneFlight.Sample> flight) {
    for (PlaneFlight.Sample sample : flight) {
      boolean onCircle = Math.abs(sample.distanceFrom(controller.getCentre())
          - controller.getRadius()) <= FixedWingController.ARRIVAL_RADIUS_TOLERANCE
          && Math.abs(sample.position().z() - controller.getCentre().z())
          <= FixedWingController.ARRIVAL_HEIGHT_TOLERANCE;
      if (sample.active() && onCircle) {
        return sample.time();
      }
    }
    return Double.POSITIVE_INFINITY;
  }

  private static List<PlaneFlight.Sample> after(List<PlaneFlight.Sample> flight, double time) {
    return flight.stream().filter(s -> s.time() >= time).toList();
  }

  @Test
  public void inCalmAirItLaunchesFliesThereAndCircles() {
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    TestPlane plane = launched(new Vector3D(15.5, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 150);

    assertTrue(firstArrival(controller, flight) < 25, "on the circle after 17.7 s, measured");
    assertTrue(controller.hasArrived(plane));
    for (PlaneFlight.Sample sample : after(flight, 60)) {
      assertEquals(40, sample.distanceFrom(CENTRE), 1, "radius at " + sample.time());
      assertEquals(30, sample.position().z(), 0.5, "height at " + sample.time());
    }
    for (PlaneFlight.Sample sample : flight) {
      assertTrue(sample.active());
      assertTrue(sample.angleOfAttack() <= MAX_ANGLE + 1e-9, "never near the stall");
      assertTrue(sample.position().z() >= 1.5 - 1e-9, "never sinks after the launch");
    }
  }

  @Test
  public void itClimbsStraightOutBeforeTurningBack() {
    // the circle is behind the launch
    FixedWingController controller = new FixedWingController(new Vector3D(-300, 0, 30), 40);
    TestPlane plane = launched(new Vector3D(15.5, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 150);

    for (PlaneFlight.Sample sample : flight) {
      if (sample.position().z() < 15) {
        assertEquals(0, sample.groundCourse(), 1e-9, "still due east at " + sample.time());
      }
    }
    assertTrue(firstArrival(controller, flight) < 40, "turned back and arrived: 32.1 s measured");
  }

  @Test
  public void inGustyWindItStaysOnTheCircleWithAirData() {
    for (Vector3D base : new Vector3D[] {new Vector3D(5, 0, 0), new Vector3D(-5, 0, 0)}) {
      for (long seed = 1; seed <= 8; seed++) {
        StepClock clock = new StepClock();
        WindField wind = new GustyWind(base, 1.5, 0.5, 2, seed, clock);
        double radius = radiusFor(5, 1.5);
        FixedWingController controller = new FixedWingController(CENTRE, radius,
            FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
        TestPlane plane = launched(intoTheWind(base));

        List<PlaneFlight.Sample> flight = PlaneFlight.fly(controller, plane, wind, clock, 200);

        String run = base + " seed " + seed;
        assertTrue(plane.isActive(), run);
        assertTrue(firstArrival(controller, flight) < 35, run + ": 29.0 s at worst, measured");
        for (PlaneFlight.Sample sample : after(flight, 140)) {
          assertEquals(radius, sample.distanceFrom(CENTRE), 3, run);
          double height = sample.position().z();
          assertTrue(height > 25 && height < 31, run + " height " + height);
          assertTrue(sample.angleOfAttack() <= MAX_ANGLE + 1e-9, run);
        }
      }
    }
  }

  @Test
  public void inAStrongCrosswindWithGustsItKeepsFlying() {
    Vector3D base = new Vector3D(0, -10, 0);
    for (long seed = 1; seed <= 8; seed++) {
      StepClock clock = new StepClock();
      WindField wind = new GustyWind(base, 1.5, 0.5, 2, seed, clock);
      double radius = radiusFor(10, 1.5);
      FixedWingController controller = new FixedWingController(CENTRE, radius,
          FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
      TestPlane plane = launched(intoTheWind(base));

      List<PlaneFlight.Sample> flight = PlaneFlight.fly(controller, plane, wind, clock, 200);

      assertTrue(plane.isActive(), "seed " + seed);
      for (PlaneFlight.Sample sample : after(flight, 140)) {
        double distance = sample.distanceFrom(CENTRE);
        assertTrue(distance > radius - 3 && distance < 1.15 * radius, "seed " + seed);
        assertTrue(sample.position().z() > 18, "seed " + seed + ": 19.8 m lowest, measured");
      }
    }
  }

  @Test
  public void withoutAirDataEvenALightWindBringsItDown() {
    // it takes its ground speed for its airspeed: launched into a 3 m/s wind it thinks it is
    // slow, then flies downwind too slowly through the air
    ConstantWind wind = new ConstantWind(new Vector3D(3, 0, 0));
    TestPlane blind = launched(intoTheWind(wind.velocity()));
    PlaneFlight.fly(new FixedWingController(CENTRE, 40), blind, wind, new StepClock(), 200);

    TestPlane informed = launched(intoTheWind(wind.velocity()));
    FixedWingController withAirData = new FixedWingController(CENTRE, 40,
        FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
    PlaneFlight.fly(withAirData, informed, wind, new StepClock(), 200);

    assertFalse(blind.isActive(), "without air data it hit the ground");
    assertTrue(informed.isActive() && withAirData.hasArrived(informed), "with it, it circles");
  }

  @Test
  public void aLaunchWithTheWindSinksButFullThrottleSavesIt() {
    // 15.5 m/s over the ground with an 8 m/s tailwind is 7.5 m/s of air, below the 9.6 m/s stall:
    // the wing at its largest safe angle cannot carry the plane, so the inner loop gives full
    // throttle until it is fast enough
    ConstantWind wind = new ConstantWind(new Vector3D(8, 0, 0));
    FixedWingController controller = new FixedWingController(CENTRE, 80,
        FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
    TestPlane plane = launched(new Vector3D(15.5, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, wind, new StepClock(), 200);

    for (PlaneFlight.Sample sample : flight) {
      if (sample.time() < 0.5) {
        assertEquals(1, sample.command().throttle(), "full throttle at " + sample.time());
      }
      assertTrue(sample.position().z() > 0.3, "0.62 m lowest, measured, at " + sample.time());
    }
    assertTrue(plane.isActive() && controller.hasArrived(plane), "then it circles");
  }

  @Test
  public void tooSlowToClimbItGathersSpeedFirst() {
    // 10.5 m/s at 20 m, asked to climb to 60 m: below 1.3 stall speeds (12.5 m/s) it holds height
    FixedWingController controller = new FixedWingController(new Vector3D(300, 0, 60), 40);
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 20))
        .flying(new Vector3D(0, 0, 20), new Vector3D(10.5, 0, 0));
    double safeSpeed = 1.3 * TestPlane.WING.stallSpeed(2, PlaneFlight.AIR.densityAt(20));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 60);

    boolean slow = true;
    for (PlaneFlight.Sample sample : flight) {
      slow = slow && sample.airspeed() < safeSpeed;
      if (slow) {
        assertEquals(20, sample.position().z(), 0.3, "holding height at " + sample.time());
      }
    }
    assertEquals(60, plane.getPosition().z(), 1, "then it climbs");
  }

  @Test
  public void highUpTheStallSpeedIsHigherSoItGathersMoreSpeedFirst() {
    // at 3000 m the air is 30 percent thinner: 1.3 stall speeds is 14.9 m/s, not 12.5 m/s
    FixedWingController controller = new FixedWingController(new Vector3D(300, 0, 3040), 40);
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 3000))
        .flying(new Vector3D(0, 0, 3000), new Vector3D(13.5, 0, 0));
    double safeSpeed = 1.3 * TestPlane.WING.stallSpeed(2, PlaneFlight.AIR.densityAt(3000));
    assertEquals(14.9, safeSpeed, 0.1);

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 3);

    for (PlaneFlight.Sample sample : flight) {
      if (sample.airspeed() >= safeSpeed) {
        break;
      }
      assertEquals(3000, sample.position().z(), 0.5, "holding height at " + sample.time());
    }
  }

  @Test
  public void handedOverInAVerticalDiveItPullsOutAndCarriesOn() {
    for (Vector3D start : new Vector3D[] {new Vector3D(0, 0, 100), new Vector3D(300, 0, 300)}) {
      TestPlane plane = new TestPlane(start).flying(start, new Vector3D(0, 0, -15));
      FixedWingController controller = new FixedWingController(CENTRE, 40);

      List<PlaneFlight.Sample> flight =
          PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 120);

      assertTrue(plane.isActive(), "from " + start + " it did not hit the ground");
      assertTrue(controller.hasArrived(plane), "and reached the circle");
      double lowest = flight.stream().mapToDouble(s -> s.position().z()).min().orElseThrow();
      assertTrue(lowest > 5, "lowest " + lowest);
    }
  }

  @Test
  public void inThinAirItFliesFasterThanItsCruiseSpeedToKeepItsHeight() {
    // at 5000 m the stall speed is 12.9 m/s: cruising at 15 m/s would leave no climb margin
    Vector3D centre = new Vector3D(300, 0, 5000);
    FixedWingController controller = new FixedWingController(centre, 60);
    TestPlane plane = new TestPlane(new Vector3D(240, 0, 5000))
        .flying(new Vector3D(240, 0, 5000), new Vector3D(0, -15, 0));
    double stallSpeed = TestPlane.WING.stallSpeed(2, PlaneFlight.AIR.densityAt(5000));
    assertEquals(12.9, stallSpeed, 0.05);

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 120);

    for (PlaneFlight.Sample sample : after(flight, 60)) {
      assertEquals(5000, sample.position().z(), 2, "height at " + sample.time());
      assertEquals(1.43 * stallSpeed, sample.airspeed(), 0.5, "aims at 1.43 stall speeds");
    }
  }

  @Test
  public void withAnEmptyBatteryItGlidesDownAndLands() {
    // 0.3 Wh lasts about 40 s at this throttle
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 1.5), new Battery(0.3, 200));
    plane.launch(new Vector3D(15.5, 0, 0));

    List<PlaneFlight.Sample> flight =
        PlaneFlight.fly(controller, plane, NoWind.INSTANCE, new StepClock(), 200);

    assertEquals(0, plane.getBatteryLevel(), 1e-12);
    assertTrue(plane.isLanded(), "landed, not crashed: " + plane.getState().name());
    PlaneFlight.Sample lastInAir = flight.stream().filter(PlaneFlight.Sample::active)
        .reduce((a, b) -> b).orElseThrow();
    assertTrue(lastInAir.velocity().z() > -2, "touched down at 1.14 m/s, measured");
  }

  @Test
  public void theSameFlightTwiceGivesTheSameResult() {
    Vector3D[] ends = new Vector3D[2];
    for (int i = 0; i < 2; i++) {
      StepClock clock = new StepClock();
      WindField wind = new GustyWind(new Vector3D(5, 0, 0), 1.5, 0.5, 2, 7, clock);
      FixedWingController controller = new FixedWingController(CENTRE, 63,
          FixedWingGains.DEFAULT, new AirData(PlaneFlight.AIR, wind));
      TestPlane plane = launched(intoTheWind(new Vector3D(5, 0, 0)));
      PlaneFlight.fly(controller, plane, wind, clock, 60);
      ends[i] = plane.getPosition();
      assertTrue(plane.isActive() && ends[i].z() > 20, "still flying");
    }
    assertEquals(ends[0], ends[1]);
  }
}
