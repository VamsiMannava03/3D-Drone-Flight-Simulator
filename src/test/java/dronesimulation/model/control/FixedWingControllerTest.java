package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.StandardAtmosphere;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link FixedWingController}: its phases, the command it gives for one step, its
 * arrival check and its argument checks. Whole flights are in {@link FixedWingFlightTest}.
 */
public class FixedWingControllerTest {

  private static final double DT = 0.01;
  private static final double EPS = 1e-9;
  private static final double MAX_ANGLE = 0.8 * Math.toRadians(14);
  private static final Vector3D CENTRE = new Vector3D(300, 0, 30);

  private static TestPlane flyingAt(Vector3D position, Vector3D velocity) {
    return new TestPlane(position).flying(position, velocity);
  }

  /** The command's nose direction, flat: which way the drone points over the ground. */
  private static double headingOf(ControlCommand command) {
    return Math.atan2(command.direction().y(), command.direction().x());
  }

  @Test
  public void anInactiveDroneGetsIdle() {
    TestPlane parked = new TestPlane(new Vector3D(0, 0, 0));
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    assertSame(ControlCommand.IDLE, controller.decide(parked, DT));
    assertEquals(Optional.empty(), controller.phase(), "a parked drone does not start");
  }

  @Test
  public void aDroneWithoutAWingIsRefused() {
    Quadcopter quad =
        new Quadcopter("quad", 1.5, 30, 0.3, new DragArea(0.02, 0.05), new Vector3D(0, 0, 10));
    quad.takeOff();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new FixedWingController(CENTRE, 40).decide(quad, DT));
    assertEquals("Drone quad has no wing: a fixed-wing controller cannot fly it", e.getMessage());
  }

  @Test
  public void belowTheLaunchHeightItClimbsStraightAlongTheLaunchCourse() {
    // launched north-east; the circle is far to the east, behind its right shoulder
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 2));
    plane.launch(new Vector3D(11, 11, 0));
    FixedWingController controller = new FixedWingController(CENTRE, 40);

    ControlCommand command = controller.decide(plane, DT);

    assertEquals(Optional.of(FixedWingController.Phase.LAUNCH), controller.phase());
    assertEquals(Math.toRadians(45), headingOf(command), 1e-9, "no turn toward the circle");
    assertTrue(command.direction().z() > 0, "nose up to climb");
  }

  @Test
  public void atTheLaunchHeightItStartsToNavigateAndNeverGoesBack() {
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 2));
    plane.launch(new Vector3D(15, 0, 0));
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    controller.decide(plane, DT);

    plane.setPosition(new Vector3D(50, 0, 15));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingController.Phase.NAVIGATE), controller.phase());

    plane.setPosition(new Vector3D(60, 0, 5));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingController.Phase.NAVIGATE), controller.phase(),
        "dipping below the launch height later does not restart the launch");
  }

  @Test
  public void aDroneHandedOverHighStartsNavigating() {
    TestPlane plane = flyingAt(new Vector3D(0, 0, 40), new Vector3D(15, 0, 0));
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingController.Phase.NAVIGATE), controller.phase());
  }

  @Test
  public void theLaunchCourseComesFromTheMotionThenThePointingThenEast() {
    FixedWingController byMotion = new FixedWingController(CENTRE, 40);
    TestPlane moving = new TestPlane(new Vector3D(0, 0, 2));
    moving.launch(new Vector3D(0, -15, 0));
    assertEquals(Math.toRadians(-90), headingOf(byMotion.decide(moving, DT)), 1e-9);

    // standing still: below 1 m/s of airspeed the command is full throttle along the course
    TestPlane pointing = new TestPlane(new Vector3D(0, 0, 2));
    pointing.launch(new Vector3D(0, 15, 0));
    pointing.setVelocity(Vector3D.ZERO);
    ControlCommand still = new FixedWingController(CENTRE, 40).decide(pointing, DT);
    assertEquals(1, still.throttle(), EPS);
    assertEquals(new Vector3D(Math.cos(Math.PI / 2), 1, 0), still.direction());

    TestPlane movingNorthPointingEast = new TestPlane(new Vector3D(0, 0, 2));
    movingNorthPointingEast.launch(new Vector3D(0, 15, 0));
    movingNorthPointingEast.setThrustDirection(new Vector3D(1, 0, 0));
    ControlCommand north =
        new FixedWingController(CENTRE, 40).decide(movingNorthPointingEast, DT);
    assertEquals(Math.toRadians(90), headingOf(north), 1e-9, "the motion wins");

    TestPlane pointingWest = new TestPlane(new Vector3D(0, 0, 2));
    pointingWest.launch(new Vector3D(-15, 0, 0));
    pointingWest.setVelocity(Vector3D.ZERO);
    ControlCommand west = new FixedWingController(CENTRE, 40).decide(pointingWest, DT);
    assertEquals(-1, west.direction().x(), EPS);

    TestPlane straightUp = new TestPlane(new Vector3D(0, 0, 2));
    straightUp.launch(new Vector3D(0, 0, 15));
    straightUp.setVelocity(Vector3D.ZERO);
    ControlCommand east = new FixedWingController(CENTRE, 40).decide(straightUp, DT);
    assertEquals(new Vector3D(1, 0, 0), east.direction());
  }

  @Test
  public void divingStraightDownItPullsOutTowardItsCourse() {
    // launched east, then dropping straight down: no ground course to turn from
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 10));
    plane.launch(new Vector3D(15, 0, 0));
    plane.setVelocity(new Vector3D(0, 0, -20));
    ControlCommand command = new FixedWingController(CENTRE, 40).decide(plane, DT);
    Vector3D nose = command.direction();
    // a full-bank pull (19.6 N) at 20 m/s needs 3.2 degrees of angle of attack, toward the east
    assertEquals(19.62 / (0.5 * 1.225 * 400 * 0.30 * 1.5 * Math.PI), nose.x(), 0.002);
    assertEquals(0, nose.y(), 1e-12);
  }

  @Test
  public void aGustDuringTheLaunchDoesNotChangeTheLaunchCourse() {
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 2));
    plane.launch(new Vector3D(15, 0, 0));
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    controller.decide(plane, DT);

    // a gust has pushed it 45 degrees left of its launch course: it turns back right
    plane.setVelocity(new Vector3D(11, 11, 0));
    ControlCommand command = controller.decide(plane, DT);
    double heading = Math.toDegrees(headingOf(command));
    assertTrue(heading > 30 && heading < 44, "turning back toward east: " + heading);
  }

  @Test
  public void farFromTheCircleOnTheWantedCourseItDoesNotTurn() {
    // 500 m east of the centre the rule asks for 177.5 degrees; flying exactly that way
    double course = Math.PI / 2 + Math.atan(2 * (500 - 40) / 40.0);
    Vector3D velocity = new Vector3D(Math.cos(course), Math.sin(course), 0).scale(15);
    TestPlane plane = flyingAt(new Vector3D(800, 0, 30), velocity);
    ControlCommand command = new FixedWingController(CENTRE, 40).decide(plane, DT);
    Vector3D left = new Vector3D(-Math.sin(course), Math.cos(course), 0);
    assertEquals(0, command.direction().dot(left), 1e-9, "no circling push this far out");
    assertEquals(course, headingOf(command), 1e-9, "pointing along its course");
  }

  @Test
  public void theCircleTurnIsAddedOnlyWithinTwiceTheRadius() {
    // on the wanted course at 1.5 R the circle's turn (V^2 / R to the left) is added; at exactly
    // 2 R and at 2.5 R it is not
    for (double distance : new double[] {60, 80, 100}) {
      double course = Math.PI / 2 + Math.atan(2 * (distance - 40) / 40.0);
      Vector3D velocity = new Vector3D(Math.cos(course), Math.sin(course), 0).scale(15);
      TestPlane plane = flyingAt(new Vector3D(300 + distance, 0, 30), velocity);
      ControlCommand command = new FixedWingController(CENTRE, 40).decide(plane, DT);
      double push = command.direction().dot(new Vector3D(-Math.sin(course), Math.cos(course), 0));
      if (distance < 80) {
        assertTrue(push > 0.05, "turning left at " + distance + " m: " + push);
      } else {
        assertEquals(0, push, 1e-9, "no circle turn at " + distance + " m");
      }
    }
  }

  @Test
  public void fromOneMetrePerSecondOfAirspeedTheWingFliesIt() {
    // 0.5 m/s: nothing to work with, full throttle straight along the course
    TestPlane crawling = new TestPlane(new Vector3D(0, 0, 2));
    crawling.launch(new Vector3D(0.5, 0, 0));
    ControlCommand idleWing = new FixedWingController(CENTRE, 40).decide(crawling, DT);
    assertEquals(new Vector3D(1, 0, 0), idleWing.direction());

    // 2 m/s: the wing law already works, nose up at its largest angle
    TestPlane slow = new TestPlane(new Vector3D(0, 0, 2));
    slow.launch(new Vector3D(2, 0, 0));
    ControlCommand wing = new FixedWingController(CENTRE, 40).decide(slow, DT);
    assertEquals(Math.sin(MAX_ANGLE), wing.direction().z(), 1e-9);
  }

  @Test
  public void withTwoMetresPerSecondOfGroundSpeedItTurnsByTheCourseLaw() {
    // diving after a launch north, moving east at 0.5 and 2 m/s over the ground
    double[] noseNorth = new double[3];
    double[] groundSpeeds = {0.5, 2, 1};
    for (int i = 0; i < 3; i++) {
      TestPlane plane = new TestPlane(new Vector3D(0, 0, 10));
      plane.launch(new Vector3D(0, 15, 0));
      FixedWingController controller = new FixedWingController(CENTRE, 40);
      controller.decide(plane, DT);
      plane.setVelocity(new Vector3D(groundSpeeds[i], 0, -20));
      noseNorth[i] = controller.decide(plane, DT).direction().y();
    }
    // pull-out: 9.81 m/s^2 toward north; course law: 2 * 1.2 * pi / 2 = 3.77 m/s^2, and at
    // exactly 1 m/s, where the course law already applies, 1.88 m/s^2
    assertTrue(noseNorth[1] > 0 && noseNorth[1] < 0.6 * noseNorth[0],
        noseNorth[0] + " " + noseNorth[1]);
    assertTrue(noseNorth[2] > 0 && noseNorth[2] < 0.6 * noseNorth[0],
        noseNorth[0] + " " + noseNorth[2]);
  }

  @Test
  public void fromExactlyOnePointThreeStallSpeedsItMayClimb() {
    // no climb "below 1.3 stall speeds": at exactly 1.3 it climbs, just under it holds height
    double stall = TestPlane.WING.stallSpeed(2, new StandardAtmosphere().densityAt(30));
    TestPlane atLimit = flyingAt(new Vector3D(0, 0, 30), new Vector3D(1.3 * stall, 0, 0));
    ControlCommand climb = WingLoop.command(atLimit, AirData.CALM, FixedWingGains.DEFAULT, 0, 0,
        3, 15);
    ControlCommand level = WingLoop.command(atLimit, AirData.CALM, FixedWingGains.DEFAULT, 0, 0,
        0, 15);
    assertTrue(climb.direction().z() > level.direction().z() + 1e-3, "climbs at 1.3");

    TestPlane under =
        flyingAt(new Vector3D(0, 0, 30), new Vector3D(Math.nextDown(1.3 * stall), 0, 0));
    assertEquals(
        WingLoop.command(under, AirData.CALM, FixedWingGains.DEFAULT, 0, 0, 0, 15),
        WingLoop.command(under, AirData.CALM, FixedWingGains.DEFAULT, 0, 0, 3, 15),
        "holds just under 1.3");
  }

  @Test
  public void withNoForceNeededTheNoseIsTheAirflow() {
    // climbing at exactly g / climbGain faster than wanted, on course and at speed: the wanted
    // acceleration is just -g, so the force needed is zero
    FixedWingGains gains = new FixedWingGains(15, Math.toRadians(45), 3, 15, 1.2, 0.5, 1, 0.6);
    Vector3D velocity = new Vector3D(15, 0, 9.81);
    TestPlane plane = flyingAt(new Vector3D(0, 0, 100), velocity);
    ControlCommand command =
        WingLoop.command(plane, AirData.CALM, gains, 0, 0, 0, velocity.magnitude());
    assertEquals(0, PlaneFlight.angleBetween(command.direction(), velocity), 1e-12);
  }

  @Test
  public void atItsLargestAngleAndStillSlowItUsesFullThrottle() {
    // level at 10.5 m/s the wing would need 11.8 degrees, over the 11.2 cap: full throttle
    TestPlane slow = flyingAt(new Vector3D(0, 0, 30), new Vector3D(10.5, 0, 0));
    ControlCommand capped =
        WingLoop.command(slow, AirData.CALM, FixedWingGains.DEFAULT, 0, 0, 0, 15);
    assertEquals(MAX_ANGLE, PlaneFlight.angleBetween(capped.direction(), slow.getVelocity()),
        1e-9);
    assertEquals(1, capped.throttle());

    // at 11 m/s it needs 10.8 degrees, just under the cap: the usual throttle, well below full
    TestPlane faster = flyingAt(new Vector3D(0, 0, 30), new Vector3D(11, 0, 0));
    ControlCommand usual =
        WingLoop.command(faster, AirData.CALM, FixedWingGains.DEFAULT, 0, 0, 0, 15);
    assertTrue(PlaneFlight.angleBetween(usual.direction(), faster.getVelocity()) < MAX_ANGLE);
    assertTrue(usual.throttle() < 0.9, "throttle " + usual.throttle());

    // asking for no airspeed at all: still raised to 1.43 stall speeds, so still too slow
    ControlCommand noSpeedWanted =
        WingLoop.command(slow, AirData.CALM, FixedWingGains.DEFAULT, 0, 0, 0, 0);
    assertEquals(capped.direction(), noSpeedWanted.direction());
    assertEquals(1, noSpeedWanted.throttle());

    // at the cap in a hard climbing turn, but already at the wanted 14 m/s: no extra throttle
    TestPlane atSpeed = flyingAt(new Vector3D(0, 0, 30), new Vector3D(14, 0, 0));
    ControlCommand turning =
        WingLoop.command(atSpeed, AirData.CALM, FixedWingGains.DEFAULT, 0, 9.81, 3, 14);
    assertEquals(MAX_ANGLE, PlaneFlight.angleBetween(turning.direction(), atSpeed.getVelocity()),
        1e-9);
    assertTrue(turning.throttle() < 0.5, "throttle " + turning.throttle());
  }

  @Test
  public void climbAndSinkRatesAreCapped() {
    // 10 m and 100 m above the circle both ask for the 3 m/s maximum sink
    TestPlane plane = flyingAt(new Vector3D(340, 0, 130), new Vector3D(0, 15, 0));
    ControlCommand near =
        new FixedWingController(new Vector3D(300, 0, 120), 40).decide(plane, DT);
    ControlCommand far = new FixedWingController(new Vector3D(300, 0, 30), 40).decide(plane, DT);
    assertEquals(near.throttle(), far.throttle(), 1e-9);
    assertEquals(near.direction().z(), far.direction().z(), 1e-6);
    ControlCommand justAbove =
        new FixedWingController(new Vector3D(300, 0, 129), 40).decide(plane, DT);
    assertTrue(justAbove.throttle() > near.throttle() + 0.01, "1 m above sinks gently");
  }

  @Test
  public void inSteadyLevelFlightItsThrustAlongTheAirflowBalancesTheDrag() {
    // at cruise speed and the circle's height, far away and heading for it: nothing to correct
    double course = Math.PI / 2 + Math.atan(2 * (10_000 - 40) / 40.0);
    Vector3D velocity = new Vector3D(Math.cos(course), Math.sin(course), 0).scale(15);
    TestPlane plane = flyingAt(new Vector3D(10_300, 0, 30), velocity);
    ControlCommand command = new FixedWingController(CENTRE, 40).decide(plane, DT);

    double angle = PlaneFlight.angleBetween(command.direction(), velocity);
    double pressure = 0.5 * new StandardAtmosphere().densityAt(30) * 15 * 15;
    double drag = pressure * (0.30 * TestPlane.WING.dragCoefficient(angle) + 0.012);
    double thrustAlong = command.throttle() * TestPlane.MAX_THRUST * Math.cos(angle);
    assertEquals(drag, thrustAlong, 1e-6);
    assertEquals(0.19, command.throttle(), 0.01, "about a fifth of the motor");
  }

  @Test
  public void farFromTheCircleItTurnsTowardTheCentre() {
    // 500 m east of the centre, flying north: the centre is to its left
    TestPlane plane = flyingAt(new Vector3D(800, 0, 30), new Vector3D(0, 15, 0));
    ControlCommand command = new FixedWingController(CENTRE, 40).decide(plane, DT);
    assertTrue(command.direction().x() < -0.05, "nose toward the west: " + command.direction());
  }

  @Test
  public void onTheCircleItBanksInwardAndFliesCounterClockwise() {
    // on the circle's east side, flying north (counter-clockwise), at the right height and speed
    TestPlane plane = flyingAt(new Vector3D(340, 0, 30), new Vector3D(0, 15, 0));
    ControlCommand command = new FixedWingController(CENTRE, 40).decide(plane, DT);
    Vector3D nose = command.direction();
    assertTrue(nose.y() > 0.9, "still along the circle: " + nose);
    assertTrue(nose.x() < 0, "banked toward the centre: " + nose);
    assertTrue(nose.z() > 0, "nose up to hold height: " + nose);
  }

  @Test
  public void insideTheCircleItHeadsOut() {
    // at the centre, flying east: the rule points 26.6 degrees left of the way out (east)
    TestPlane plane = flyingAt(new Vector3D(300, 0, 30), new Vector3D(15, 0, 0));
    ControlCommand command = new FixedWingController(CENTRE, 40).decide(plane, DT);
    assertTrue(command.direction().y() > 0, "turning left, toward the rule's course");
  }

  @Test
  public void itNeverAsksForAnAngleOfAttackPastEightTenthsOfTheStall() {
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    for (double speed = 6; speed <= 30; speed += 2) {
      for (double climb = -6; climb <= 6; climb += 3) {
        for (double height = 2; height <= 80; height += 26) {
          Vector3D velocity = new Vector3D(speed, 0, climb);
          TestPlane plane = flyingAt(new Vector3D(100, 50, height), velocity);
          ControlCommand command = controller.decide(plane, DT);
          double angle = PlaneFlight.angleBetween(command.direction(), velocity);
          assertTrue(angle <= MAX_ANGLE + 1e-12,
              "speed " + speed + " climb " + climb + " height " + height + ": " + angle);
          assertTrue(command.throttle() >= 0 && command.throttle() <= 1);
        }
      }
    }
  }

  @Test
  public void itUsesTheAirspeedFromItsAirData() {
    // flying 15 m/s into a 10 m/s headwind: 25 m/s through the air, so less angle of attack
    Vector3D velocity = new Vector3D(15, 0, 0);
    TestPlane plane = flyingAt(new Vector3D(340, 0, 30), velocity);
    AirData headwind =
        new AirData(new StandardAtmosphere(), new ConstantWind(new Vector3D(-10, 0, 0)));
    double calm = PlaneFlight.angleBetween(
        new FixedWingController(CENTRE, 40).decide(plane, DT).direction(), velocity);
    double windy = PlaneFlight.angleBetween(new FixedWingController(CENTRE, 40,
        FixedWingGains.DEFAULT, headwind).decide(plane, DT).direction(), velocity);
    assertTrue(windy < 0.5 * calm, "calm " + calm + ", windy " + windy);
  }

  @Test
  public void itHasArrivedOnlyWhenFlyingOnTheCircleAtItsHeight() {
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    Vector3D velocity = new Vector3D(0, 15, 0);
    assertTrue(controller.hasArrived(flyingAt(new Vector3D(340, 0, 30), velocity)));
    assertTrue(controller.hasArrived(flyingAt(new Vector3D(300, -45, 32), velocity)),
        "5 m out and 2 m up is still on it");
    assertFalse(controller.hasArrived(flyingAt(new Vector3D(346, 0, 30), velocity)));
    assertFalse(controller.hasArrived(flyingAt(new Vector3D(334, 0, 30), velocity)));
    assertFalse(controller.hasArrived(flyingAt(new Vector3D(340, 0, 32.5), velocity)));
    assertFalse(controller.hasArrived(flyingAt(new Vector3D(340, 0, 27.5), velocity)));
    TestPlane landed = flyingAt(new Vector3D(340, 0, 30), velocity);
    landed.land();
    landed.onGroundContact(1);
    assertFalse(controller.hasArrived(landed), "a landed drone is not flying the circle");
  }

  @Test
  public void itFollowsTheGainsItIsGiven() {
    FixedWingGains highLaunch =
        new FixedWingGains(15, Math.toRadians(45), 3, 25, 1.2, 0.5, 1.5, 0.6);
    FixedWingController controller =
        new FixedWingController(CENTRE, 40, highLaunch, AirData.CALM);
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 20));
    plane.launch(new Vector3D(15, 0, 0));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingController.Phase.LAUNCH), controller.phase(),
        "20 m is below a 25 m launch height");

    // 1 m below the circle: a gentler height gain asks for a slower climb
    FixedWingGains gentle = new FixedWingGains(15, Math.toRadians(45), 3, 15, 1.2, 0.1, 1.5, 0.6);
    TestPlane below = flyingAt(new Vector3D(340, 0, 29), new Vector3D(0, 15, 0));
    ControlCommand normal = new FixedWingController(CENTRE, 40).decide(below, DT);
    ControlCommand soft =
        new FixedWingController(CENTRE, 40, gentle, AirData.CALM).decide(below, DT);
    assertTrue(soft.direction().z() < normal.direction().z(), "less nose up");
  }

  @Test
  public void tooSlowItStillSinksWhenItIsTooHigh() {
    // 11 m/s, below 1.3 stall speeds: it may not climb, but it may and does sink
    Vector3D slow = new Vector3D(0, 11, 0);
    ControlCommand level = new FixedWingController(CENTRE, 40)
        .decide(flyingAt(new Vector3D(340, 0, 30), slow), DT);
    ControlCommand high = new FixedWingController(CENTRE, 40)
        .decide(flyingAt(new Vector3D(340, 0, 40), slow), DT);
    assertTrue(high.direction().z() < level.direction().z() - 0.01, "nose lower to sink");
  }

  @Test
  public void resetForgetsThePhase() {
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    controller.decide(flyingAt(new Vector3D(0, 0, 40), new Vector3D(15, 0, 0)), DT);
    controller.reset();
    assertEquals(Optional.empty(), controller.phase());
    controller.decide(flyingAt(new Vector3D(0, 0, 5), new Vector3D(15, 0, 0)), DT);
    assertEquals(Optional.of(FixedWingController.Phase.LAUNCH), controller.phase());
  }

  @Test
  public void keepsWhatItWasGiven() {
    AirData air = new AirData(new StandardAtmosphere(), new ConstantWind(Vector3D.ZERO));
    FixedWingController controller =
        new FixedWingController(CENTRE, 50, FixedWingGains.DEFAULT, air);
    assertEquals(CENTRE, controller.getCentre());
    assertEquals(50, controller.getRadius(), EPS);
    assertSame(FixedWingGains.DEFAULT, controller.getGains());
    assertSame(air, controller.getAirData());
    assertEquals(Optional.of(CENTRE), controller.target());
    assertSame(AirData.CALM, new FixedWingController(CENTRE, 40).getAirData());
  }

  @Test
  public void rejectsACircleTighterThanItCanTurn() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new FixedWingController(CENTRE, 22));
    assertEquals("Radius must be at least the tightest turn at cruise speed, 22.9 m, but was 22.0",
        e.getMessage());
    assertThrows(IllegalArgumentException.class,
        () -> new FixedWingController(CENTRE, Double.POSITIVE_INFINITY));
    new FixedWingController(CENTRE, FixedWingGains.DEFAULT.minimumRadius(0));
  }

  @Test
  public void rejectsBadArguments() {
    FixedWingController controller = new FixedWingController(CENTRE, 40);
    TestPlane plane = flyingAt(new Vector3D(0, 0, 40), new Vector3D(15, 0, 0));
    assertEquals("drone must not be null",
        assertThrows(NullPointerException.class, () -> controller.decide(null, DT)).getMessage());
    assertEquals("Time step must be positive and finite but was 0.0",
        assertThrows(IllegalArgumentException.class, () -> controller.decide(plane, 0))
            .getMessage());
    assertThrows(IllegalArgumentException.class, () -> controller.decide(plane, Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> controller.decide(plane, Double.POSITIVE_INFINITY));
    assertThrows(NullPointerException.class, () -> controller.hasArrived(null));
    assertEquals("centre must not be null", assertThrows(NullPointerException.class,
        () -> new FixedWingController(null, 40)).getMessage());
    assertEquals("gains must not be null", assertThrows(NullPointerException.class,
        () -> new FixedWingController(CENTRE, 40, null, AirData.CALM)).getMessage());
    assertEquals("air must not be null", assertThrows(NullPointerException.class,
        () -> new FixedWingController(CENTRE, 40, FixedWingGains.DEFAULT, null)).getMessage());
  }
}
