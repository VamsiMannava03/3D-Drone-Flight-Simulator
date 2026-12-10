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
 * Unit tests for {@link FixedWingLandingController}: its geometry, phases, the command it gives
 * on the approach and on final, and its arrival and argument checks. Whole landings are in
 * {@link FixedWingLandingFlightTest}.
 */
public class FixedWingLandingControllerTest {

  private static final double DT = 0.01;
  private static final double EPS = 1e-9;
  private static final Vector3D EAST = new Vector3D(1, 0, 0);

  private static TestPlane flyingAt(Vector3D position, Vector3D velocity) {
    return new TestPlane(position).flying(position, velocity);
  }

  private static FixedWingLandingController landingEastAtOrigin() {
    return new FixedWingLandingController(Vector3D.ZERO, EAST);
  }

  /** A controller landing east at x, already on final: it saw a drone on its glide path. */
  private static FixedWingLandingController onFinalLandingAt(double x) {
    FixedWingLandingController controller =
        new FixedWingLandingController(new Vector3D(x, 0, 0), EAST);
    controller.decide(flyingAt(new Vector3D(x - 50, 0, 3.5), new Vector3D(14, 0, 0)), DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase());
    return controller;
  }

  private static double headingOf(ControlCommand command) {
    return Math.atan2(command.direction().y(), command.direction().x());
  }

  @Test
  public void theApproachPointIsOnTheLineBeforeTouchdownAtTheGlidePathHeight() {
    FixedWingLandingController controller =
        new FixedWingLandingController(new Vector3D(100, 50, 7), new Vector3D(0, 2, 5));
    assertEquals(new Vector3D(100, 50, 0), controller.getTouchdown(), "on the ground");
    assertEquals(new Vector3D(0, 1, 0), controller.getDirection(), "flat and of length 1");
    // 200 m before touchdown along the line, 200 * 0.07 = 14 m up
    Vector3D approach = controller.getApproachPoint();
    assertEquals(100, approach.x(), EPS);
    assertEquals(-150, approach.y(), EPS);
    assertEquals(14, approach.z(), EPS);
    assertEquals(Optional.of(new Vector3D(100, 50, 0)), controller.target());
  }

  @Test
  public void anInactiveDroneGetsIdle() {
    FixedWingLandingController controller = landingEastAtOrigin();
    assertSame(ControlCommand.IDLE, controller.decide(new TestPlane(Vector3D.ZERO), DT));
    assertEquals(Optional.empty(), controller.phase());
  }

  @Test
  public void aDroneWithoutAWingIsRefused() {
    Quadcopter quad =
        new Quadcopter("quad", 1.5, 30, 0.3, new DragArea(0.02, 0.05), new Vector3D(0, 0, 10));
    quad.takeOff();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> landingEastAtOrigin().decide(quad, DT));
    assertEquals("Drone quad has no wing: a fixed-wing controller cannot fly it", e.getMessage());
  }

  @Test
  public void farAwayItFliesToTheApproachPoint() {
    // north of the approach point (-200, 0, 14) and flying straight at it
    TestPlane plane = flyingAt(new Vector3D(-200, 300, 30), new Vector3D(0, -15, 0));
    FixedWingLandingController controller = landingEastAtOrigin();
    ControlCommand command = controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase());
    assertEquals(Math.toRadians(-90), headingOf(command), 1e-9, "straight at it");
    ControlCommand level = landingEastAtOrigin()
        .decide(flyingAt(new Vector3D(-200, 300, 14), new Vector3D(0, -15, 0)), DT);
    assertTrue(command.direction().z() < level.direction().z() - 0.02, "sinking toward 14 m");
  }

  @Test
  public void nearTheApproachPointItTurnsOntoFinalAndStaysOnItBeforeTheTouchdownPoint() {
    FixedWingLandingController controller = landingEastAtOrigin();
    // exactly 50 m from the approach point, flying away from the runway
    TestPlane plane = flyingAt(new Vector3D(-250, 0, 14), new Vector3D(-15, 0, 0));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase());

    plane.setPosition(new Vector3D(-400, 200, 30));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase());
  }

  @Test
  public void overTheApproachPointButTooHighItKeepsApproaching() {
    // 5 m above the 14 m approach height is low enough; any higher is not
    FixedWingLandingController low = landingEastAtOrigin();
    low.decide(flyingAt(new Vector3D(-200, 0, 19), new Vector3D(-15, 0, 0)), DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), low.phase());
    FixedWingLandingController high = landingEastAtOrigin();
    high.decide(flyingAt(new Vector3D(-200, 0, 19.01), new Vector3D(-15, 0, 0)), DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), high.phase());
  }

  @Test
  public void justOutsideTheCaptureDistanceItIsStillApproaching() {
    FixedWingLandingController controller = landingEastAtOrigin();
    controller.decide(flyingAt(new Vector3D(-250.01, 0, 14), new Vector3D(-15, 0, 0)), DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase());
  }

  @Test
  public void aDroneAlreadyOnFinalStartsThere() {
    // inside the corridor: 37.5 m each side at 150 m to go, 10 m near touchdown; heading within
    // 45 degrees of east; at most 5 m above the glide path (7 m at 100 m to go)
    Vector3D[][] onFinal = {
        {new Vector3D(-150, 37.5, 10), new Vector3D(14, 0, 0)},
        {new Vector3D(-150, -37.5, 10), new Vector3D(14, 0, 0)},
        {new Vector3D(-20, 10, 2), new Vector3D(14, 0, 0)},
        {new Vector3D(-100, 0, 7), new Vector3D(14, 13.9, 0)},
        {new Vector3D(-100, 0, 7), new Vector3D(14, -13.9, 0)},
        {new Vector3D(-100, 0, 12), new Vector3D(14, 0, 0)}};
    for (Vector3D[] state : onFinal) {
      FixedWingLandingController controller = landingEastAtOrigin();
      controller.decide(flyingAt(state[0], state[1]), DT);
      assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase(),
          "at " + state[0] + " moving " + state[1]);
    }

    // not on final: heading away or more than 45 degrees off, outside the corridor on either
    // side, too high, past touchdown, at it, or before the approach point
    Vector3D[][] notOnFinal = {
        {new Vector3D(-100, 0, 12.01), new Vector3D(14, 0, 0)},
        {new Vector3D(-100, 0, 10), new Vector3D(-14, 0, 0)},
        {new Vector3D(-100, 0, 7), new Vector3D(14, 14.1, 0)},
        {new Vector3D(-100, 0, 7), new Vector3D(14, 14, 0)},
        {new Vector3D(-100, 0, 7), new Vector3D(14, -14.1, 0)},
        {new Vector3D(-120, 0, 10), new Vector3D(0, 14, 0)},
        {new Vector3D(-150, 37.6, 10), new Vector3D(14, 0, 0)},
        {new Vector3D(-150, -37.6, 10), new Vector3D(14, 0, 0)},
        {new Vector3D(-20, 10.1, 2), new Vector3D(14, 0, 0)},
        {new Vector3D(10, 0, 1), new Vector3D(14, 0, 0)},
        {new Vector3D(0, 0, 1), new Vector3D(14, 0, 0)},
        {new Vector3D(-320, 0, 10), new Vector3D(14, 0, 0)}};
    for (Vector3D[] state : notOnFinal) {
      FixedWingLandingController controller = landingEastAtOrigin();
      controller.decide(flyingAt(state[0], state[1]), DT);
      assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase(),
          "at " + state[0] + " moving " + state[1]);
    }
  }

  @Test
  public void onFinalItSteersBackOntoTheLine() {
    // 20 m left of the line, heading east: it turns right, toward the line
    TestPlane left = flyingAt(new Vector3D(-150, 20, 10.5), new Vector3D(14, 0, 0));
    ControlCommand command = landingEastAtOrigin().decide(left, DT);
    assertTrue(command.direction().y() < -0.01, "nose to the right: " + command.direction());

    // on the line and the glide path: straight ahead
    TestPlane onLine = flyingAt(new Vector3D(-150, 0, 10.5), new Vector3D(14, 0, 0));
    assertEquals(0, headingOf(landingEastAtOrigin().decide(onLine, DT)), 1e-9);
  }

  @Test
  public void onFinalItFliesTheVectorFieldCourse() {
    // 20 m left of the line the course is -atan(0.05 * 20) = -45 degrees; flying it, no turn
    double course = -Math.atan(0.05 * 20);
    Vector3D velocity = new Vector3D(Math.cos(course), Math.sin(course), 0).scale(14);
    TestPlane plane = flyingAt(new Vector3D(-150, 20, 10.5), velocity);
    ControlCommand command = landingEastAtOrigin().decide(plane, DT);
    Vector3D left = new Vector3D(-Math.sin(course), Math.cos(course), 0);
    assertEquals(0, command.direction().dot(left), 1e-9);
    assertEquals(course, headingOf(command), 1e-9);
  }

  @Test
  public void aboveTheGlidePathItComesDownFaster() {
    Vector3D velocity = new Vector3D(14, 0, 0);
    ControlCommand onPath = landingEastAtOrigin()
        .decide(flyingAt(new Vector3D(-150, 0, 10.5), velocity), DT);
    ControlCommand above = landingEastAtOrigin()
        .decide(flyingAt(new Vector3D(-150, 0, 13.5), velocity), DT);
    assertTrue(above.direction().z() < onPath.direction().z() - 0.01, "nose lower");
  }

  @Test
  public void itNeverAsksToSinkFasterThanTwoMetresPerSecond() {
    // at 12.54 m, 150 m out at 14 m/s: 0.5 (10.5 - 12.54) - 0.07 * 14 = -2 m/s, just the cap
    TestPlane plane = flyingAt(new Vector3D(-150, 0, 12.54), new Vector3D(14, 0, 0));
    ControlCommand atCap = landingEastAtOrigin().decide(plane, DT);
    // a touchdown point 100 m nearer, once on final, asks for -5.5 m/s and gets the same -2
    ControlCommand far = onFinalLandingAt(-100).decide(plane, DT);
    // one 5 m further asks for -1.83 m/s and gets it
    ControlCommand under = onFinalLandingAt(5).decide(plane, DT);
    assertEquals(far.throttle(), atCap.throttle(), 1e-12);
    assertEquals(far.direction().z(), atCap.direction().z(), 1e-12);
    assertTrue(under.direction().z() > atCap.direction().z() + 1e-4, "sinks less");
  }

  @Test
  public void pastTheTouchdownPointItAimsForTheGroundNotBelowIt() {
    // on final, then 8 m past the touchdown point at 1 m: the glide path stays at the ground
    FixedWingLandingController overshot = landingEastAtOrigin();
    TestPlane plane = flyingAt(new Vector3D(-150, 0, 10.5), new Vector3D(14, 0, 0));
    overshot.decide(plane, DT);
    plane.setPosition(new Vector3D(8, 0, 1));
    ControlCommand command = overshot.decide(plane, DT);

    // the same as for a touchdown point right below it
    FixedWingLandingController below =
        new FixedWingLandingController(new Vector3D(8, 0, 0), EAST);
    below.decide(flyingAt(new Vector3D(-142, 0, 10.5), new Vector3D(14, 0, 0)), DT);
    assertEquals(below.decide(plane, DT), command);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), overshot.phase());
  }

  @Test
  public void moreThanTenMetresPastTheTouchdownPointItGoesAround() {
    FixedWingLandingController controller = landingEastAtOrigin();
    TestPlane plane = flyingAt(new Vector3D(-150, 0, 10.5), new Vector3D(14, 0, 0));
    controller.decide(plane, DT);
    plane.setPosition(new Vector3D(10, 3, 1));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase(),
        "10 m past still counts as a landing");
    plane.setPosition(new Vector3D(10.01, 3, 1));
    ControlCommand command = controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase());
    FixedWingLandingController fresh = landingEastAtOrigin();
    assertEquals(fresh.decide(plane, DT), command, "flies back to the approach point");
  }

  @Test
  public void itGoesAroundOnceAndThenLandsLong() {
    FixedWingLandingController controller = landingEastAtOrigin();
    TestPlane plane = flyingAt(new Vector3D(-150, 0, 10.5), new Vector3D(14, 0, 0));
    controller.decide(plane, DT);
    plane.setPosition(new Vector3D(10.01, 3, 1));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase());
    // back on final, and past the point again: no second go-around
    plane.setPosition(new Vector3D(-150, 0, 10.5));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase());
    plane.setPosition(new Vector3D(30, 3, 1));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase(),
        "it lands long");
    controller.reset();
    controller.decide(flyingAt(new Vector3D(-150, 0, 10.5), new Vector3D(14, 0, 0)), DT);
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase(),
        "reset gives it a go-around again");
  }

  @Test
  public void goingAroundWhileStillTakingOffDoesNotUseUpTheGoAround() {
    FixedWingLandingController controller = landingEastAtOrigin();
    Vector3D start = new Vector3D(-150, 0, 10.5);
    TestPlane plane = new TestPlane(start);
    plane.launch(new Vector3D(14, 0, 0));
    controller.decide(plane, DT);
    plane.setPosition(new Vector3D(10.01, 3, 1));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase());
    // the take-off ends: the real landing still gets its one go-around
    plane.climbComplete();
    plane.setPosition(start);
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase());
    plane.setPosition(new Vector3D(10.01, 3, 1));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase());
  }

  @Test
  public void theGoAroundIsMeasuredAlongTheLandingDirection() {
    // landing north: 10 m past the point is along y, and the 3 m to the side do not count
    FixedWingLandingController controller =
        new FixedWingLandingController(Vector3D.ZERO, new Vector3D(0, 1, 0));
    TestPlane plane = flyingAt(new Vector3D(0, -150, 10.5), new Vector3D(0, 14, 0));
    controller.decide(plane, DT);
    plane.setPosition(new Vector3D(3, 10, 1));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase());
    plane.setPosition(new Vector3D(3, 10.01, 1));
    controller.decide(plane, DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.APPROACH), controller.phase());
  }

  @Test
  public void onTheApproachItFliesLevelAtCruiseSpeed() {
    // at the approach height, cruise speed, heading straight for the approach point
    TestPlane plane = flyingAt(new Vector3D(-2000, 0, 14), new Vector3D(15, 0, 0));
    ControlCommand command = landingEastAtOrigin().decide(plane, DT);
    double angle = PlaneFlight.angleBetween(command.direction(), plane.getVelocity());
    double pressure = 0.5 * new StandardAtmosphere().densityAt(14) * 15 * 15;
    double drag = pressure * (0.30 * TestPlane.WING.dragCoefficient(angle) + 0.012);
    assertEquals(drag, command.throttle() * TestPlane.MAX_THRUST * Math.cos(angle), 1e-6,
        "thrust along the airflow just balances the drag: no speed change wanted");
    assertEquals(2 * 9.81 / (pressure * 0.30 * TestPlane.WING.liftSlope()), angle, 1e-9,
        "the lift just carries the weight: no climb or sink wanted");
  }

  @Test
  public void onTheApproachTheClimbRateIsCapped() {
    // 10 m and 20 m above the approach height both ask for the 3 m/s maximum sink
    Vector3D velocity = new Vector3D(15, 0, 0);
    ControlCommand ten = landingEastAtOrigin()
        .decide(flyingAt(new Vector3D(-2000, 0, 24), velocity), DT);
    ControlCommand twenty = landingEastAtOrigin()
        .decide(flyingAt(new Vector3D(-2000, 0, 34), velocity), DT);
    assertEquals(ten.direction().z(), twenty.direction().z(), 1e-3);
    ControlCommand two = landingEastAtOrigin()
        .decide(flyingAt(new Vector3D(-2000, 0, 16), velocity), DT);
    assertTrue(two.direction().z() > ten.direction().z() + 0.005, "2 m above sinks gently");
  }

  @Test
  public void onTheGlidePathAtTheApproachSpeedItWantsNoChange() {
    // on the line and the glide path, at 1.43 stall speeds, sinking exactly along the path
    double height = 10.5;
    double speed = WingLoop.SAFE_AIRSPEED_FACTOR
        * TestPlane.WING.stallSpeed(2, new StandardAtmosphere().densityAt(height));
    double slope = Math.atan(FixedWingLandingController.GLIDE_SLOPE);
    Vector3D velocity = new Vector3D(Math.cos(slope), 0, -Math.sin(slope)).scale(speed);
    TestPlane plane = flyingAt(new Vector3D(-150, 0, height), velocity);
    ControlCommand command = landingEastAtOrigin().decide(plane, DT);

    // nothing to correct: the force is just the weight, so thrust plus gravity along the airflow
    // balance the drag
    double angle = PlaneFlight.angleBetween(command.direction(), velocity);
    double pressure = 0.5 * new StandardAtmosphere().densityAt(height) * speed * speed;
    double drag = pressure * (0.30 * TestPlane.WING.dragCoefficient(angle) + 0.012);
    double gravityAlong = 2 * 9.81 * velocity.normalize().z();
    double thrustAlong = command.throttle() * TestPlane.MAX_THRUST * Math.cos(angle);
    assertEquals(drag + gravityAlong, thrustAlong, 1e-6);
  }

  @Test
  public void aDroneStillTakingOffOnFinalClimbsToItsHold() {
    // on final at 5 m, one flying and one still taking off
    Vector3D velocity = new Vector3D(14, 0, 0);
    TestPlane flying = flyingAt(new Vector3D(-50, 0, 5), velocity);
    TestPlane takingOff = new TestPlane(new Vector3D(-50, 0, 5));
    takingOff.launch(velocity);
    ControlCommand down = landingEastAtOrigin().decide(flying, DT);
    ControlCommand hold = landingEastAtOrigin().decide(takingOff, DT);
    assertTrue(hold.direction().z() > down.direction().z() + 0.01, "climbs back up");
    // 11 m below the 16 m hold asks for 5.5 m/s and gets the 3 m/s maximum climb
    assertEquals(WingLoop.command(takingOff, AirData.CALM, FixedWingGains.DEFAULT, 0, 0, 3, 0),
        hold);
  }

  @Test
  public void aDroneStillTakingOffIsHeldAboveItsLaunchHeight() {
    // on the line near the approach point, level: held at 16 m (1 m above the 15 m launch
    // height) with the defaults, at the 14 m approach height with a 10 m launch height
    FixedWingGains lowLaunch =
        new FixedWingGains(15, Math.toRadians(45), 3, 10, 1.2, 0.5, 1.5, 0.6);
    for (Object[] c : new Object[][] {{FixedWingGains.DEFAULT, 16.0}, {lowLaunch, 200 * 0.07}}) {
      FixedWingGains gains = (FixedWingGains) c[0];
      double hold = (double) c[1];
      TestPlane plane = new TestPlane(new Vector3D(-180, 0, hold));
      plane.launch(new Vector3D(14, 0, 0));
      ControlCommand command =
          new FixedWingLandingController(Vector3D.ZERO, EAST, gains, AirData.CALM)
              .decide(plane, DT);
      assertEquals(WingLoop.command(plane, AirData.CALM, gains, 0, 0, 0, 0), command,
          "no climb wanted at " + hold + " m");
    }
  }

  @Test
  public void itUsesTheAirspeedFromItsAirData() {
    // landing east into a 10 m/s headwind: 24 m/s through the air instead of 14
    Vector3D velocity = new Vector3D(14, 0, 0);
    TestPlane plane = flyingAt(new Vector3D(-150, 0, 10.5), velocity);
    AirData headwind =
        new AirData(new StandardAtmosphere(), new ConstantWind(new Vector3D(-10, 0, 0)));
    double calm = PlaneFlight.angleBetween(
        landingEastAtOrigin().decide(plane, DT).direction(), velocity);
    double windy = PlaneFlight.angleBetween(new FixedWingLandingController(Vector3D.ZERO, EAST,
        FixedWingGains.DEFAULT, headwind).decide(plane, DT).direction(), velocity);
    assertTrue(windy < 0.5 * calm, "calm " + calm + ", windy " + windy);
  }

  @Test
  public void itHasArrivedWhenLandedWithinTenMetres() {
    FixedWingLandingController controller = landingEastAtOrigin();
    TestPlane near = flyingAt(new Vector3D(6, 8, 0.5), new Vector3D(14, 0, -1));
    assertFalse(controller.hasArrived(near), "still flying");
    near.onGroundContact(1);
    assertTrue(controller.hasArrived(near), "landed 10 m away");
    TestPlane far = flyingAt(new Vector3D(10.1, 0, 0.5), new Vector3D(14, 0, -1));
    far.onGroundContact(1);
    assertFalse(controller.hasArrived(far), "landed 10.1 m away");
  }

  @Test
  public void resetForgetsThePhase() {
    FixedWingLandingController controller = landingEastAtOrigin();
    controller.decide(flyingAt(new Vector3D(-150, 0, 10), new Vector3D(14, 0, 0)), DT);
    assertEquals(Optional.of(FixedWingLandingController.Phase.FINAL), controller.phase());
    controller.reset();
    assertEquals(Optional.empty(), controller.phase());
  }

  @Test
  public void keepsWhatItWasGiven() {
    AirData air = new AirData(new StandardAtmosphere(), new ConstantWind(Vector3D.ZERO));
    FixedWingGains gains = new FixedWingGains(15, Math.toRadians(45), 3, 15, 1.2, 0.5, 1.5, 0.6);
    FixedWingLandingController controller =
        new FixedWingLandingController(Vector3D.ZERO, EAST, gains, air);
    assertSame(gains, controller.getGains());
    assertSame(air, controller.getAirData());
    FixedWingLandingController calm = landingEastAtOrigin();
    assertSame(FixedWingGains.DEFAULT, calm.getGains());
    assertSame(AirData.CALM, calm.getAirData());
  }

  @Test
  public void rejectsBadArguments() {
    FixedWingLandingController controller = landingEastAtOrigin();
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
    assertEquals("direction must have a horizontal part", assertThrows(
        IllegalArgumentException.class,
        () -> new FixedWingLandingController(Vector3D.ZERO, Vector3D.UP)).getMessage());
    assertEquals("touchdown must not be null", assertThrows(NullPointerException.class,
        () -> new FixedWingLandingController(null, EAST)).getMessage());
    assertEquals("direction must not be null", assertThrows(NullPointerException.class,
        () -> new FixedWingLandingController(Vector3D.ZERO, null)).getMessage());
    assertEquals("gains must not be null", assertThrows(NullPointerException.class,
        () -> new FixedWingLandingController(Vector3D.ZERO, EAST, null, AirData.CALM))
        .getMessage());
    assertEquals("air must not be null", assertThrows(NullPointerException.class,
        () -> new FixedWingLandingController(Vector3D.ZERO, EAST, FixedWingGains.DEFAULT, null))
        .getMessage());
  }
}
