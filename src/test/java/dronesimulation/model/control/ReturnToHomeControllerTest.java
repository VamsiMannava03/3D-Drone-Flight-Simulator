package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ReturnToHomeController.Phase;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ReturnToHomeController}, one decision at a time: the phases it picks, the
 * descent speed it asks for, and its settings. {@link ReturnToHomeFlightTest} flies it.
 */
public class ReturnToHomeControllerTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final Vector3D HOME = Vector3D.ZERO;
  private static final double HOVER_FORCE = TestDrone.MASS * PhysicsConstants.GRAVITY;

  private static ReturnToHomeController startedAt(Vector3D position, Vector3D velocity) {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    rth.decide(new TestDrone(position, velocity), DT);
    return rth;
  }

  /** The vertical force a command asks for, in newtons. */
  private static double upForce(ControlCommand command) {
    return command.throttle() * TestDrone.MAX_THRUST * command.direction().z();
  }

  @Test
  public void climbsStraightUpFirstWhenBelowTheReturnAltitude() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    ControlCommand command = rth.decide(new TestDrone(new Vector3D(30, 0, 2)), DT);

    assertEquals(Phase.CLIMB, rth.phase());
    assertEquals(Vector3D.UP, command.direction(), "no sideways push while climbing");
    assertTrue(upForce(command) > HOVER_FORCE, "climbing needs more than hover thrust");
  }

  @Test
  public void theClimbEndsHalfAMetreBelowTheReturnAltitude() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    TestDrone drone = new TestDrone(new Vector3D(30, 0, 2));
    rth.decide(drone, DT);

    drone.teleport(new Vector3D(30, 0, 14.49), Vector3D.ZERO);
    rth.decide(drone, DT);
    assertEquals(Phase.CLIMB, rth.phase());

    drone.teleport(new Vector3D(30, 0, 14.5), Vector3D.ZERO);
    ControlCommand command = rth.decide(drone, DT);
    assertEquals(Phase.RETURN, rth.phase());
    assertTrue(command.direction().x() < 0, "now heads for home");
    assertTrue(upForce(command) > HOVER_FORCE + 1, "and still climbs the last half metre");
  }

  @Test
  public void aDronePushedAsideWhileClimbingComesBackOverWhereItStarted() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    TestDrone drone = new TestDrone(new Vector3D(30, 0, 2));
    rth.decide(drone, DT);

    drone.teleport(new Vector3D(29, 0, 5), Vector3D.ZERO);
    ControlCommand command = rth.decide(drone, DT);
    assertEquals(Phase.CLIMB, rth.phase());
    assertTrue(command.direction().x() > 0, "back towards x = 30, away from home");
  }

  @Test
  public void aDroneAboveTheReturnAltitudeFliesHomeAtItsOwnHeight() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    ControlCommand command = rth.decide(new TestDrone(new Vector3D(30, 0, 25)), DT);

    assertEquals(Phase.RETURN, rth.phase());
    assertTrue(command.direction().x() < 0, "heads for home");
    assertEquals(HOVER_FORCE, upForce(command), 1e-9, "neither climbs nor sinks");
  }

  @Test
  public void aHigherReturnAltitudeMakesItClimbFirst() {
    ReturnToHomeController rth =
        new ReturnToHomeController(HOME, 40, ControlGains.DEFAULT);
    rth.decide(new TestDrone(new Vector3D(30, 0, 25)), DT);

    assertEquals(Phase.CLIMB, rth.phase());
  }

  @Test
  public void aDroneAlreadyOverHomeDescendsWithoutClimbing() {
    assertEquals(Phase.DESCEND, startedAt(new Vector3D(0.5, 0, 2), Vector3D.ZERO).phase());
    assertEquals(Phase.DESCEND,
        startedAt(new Vector3D(0, 0, 15), new Vector3D(0.5, 0, -3)).phase(),
        "only the sideways speed counts");
    assertEquals(Phase.RETURN, startedAt(new Vector3D(0.51, 0, 2), Vector3D.ZERO).phase(),
        "just outside, but too close to home to climb");
    assertEquals(Phase.RETURN,
        startedAt(new Vector3D(0, 0, 15), new Vector3D(0.51, 0, 0)).phase(),
        "too fast to count as over home");
  }

  @Test
  public void nearHomeItClimbsToAtMostThreeTimesItsDistanceFromHome() {
    // 3 m from home: the cone allows 3 * 3 = 9 m, below the 15 m return altitude
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    TestDrone drone = new TestDrone(new Vector3D(3, 0, 2));
    rth.decide(drone, DT);
    assertEquals(Phase.CLIMB, rth.phase());

    drone.teleport(new Vector3D(3, 0, 8.49), Vector3D.ZERO);
    rth.decide(drone, DT);
    assertEquals(Phase.CLIMB, rth.phase());
    drone.teleport(new Vector3D(3, 0, 8.5), Vector3D.ZERO);
    rth.decide(drone, DT);
    assertEquals(Phase.RETURN, rth.phase(), "9 m is enough this close to home");

    ReturnToHomeController far = new ReturnToHomeController(HOME);
    TestDrone farDrone = new TestDrone(new Vector3D(5, 0, 14.4));
    far.decide(farDrone, DT);
    assertEquals(Phase.CLIMB, far.phase(), "from 5 m away the cone reaches the 15 m altitude");
  }

  @Test
  public void theConeIsMeasuredSidewaysFromHomeInAnyDirection() {
    // Home away from the origin, the drone 3 m from it diagonally (1.8 m and 2.4 m): again 9 m
    Vector3D home = new Vector3D(10, 20, 0);
    ReturnToHomeController rth = new ReturnToHomeController(home);
    TestDrone drone = new TestDrone(new Vector3D(11.8, 22.4, 2));
    rth.decide(drone, DT);

    // a little room around the 8.5 m switch: 1.8 and 2.4 are not exact in binary
    drone.teleport(new Vector3D(11.8, 22.4, 8.48), Vector3D.ZERO);
    rth.decide(drone, DT);
    assertEquals(Phase.CLIMB, rth.phase());
    drone.teleport(new Vector3D(11.8, 22.4, 8.52), Vector3D.ZERO);
    rth.decide(drone, DT);
    assertEquals(Phase.RETURN, rth.phase());
  }

  @Test
  public void aDroneJustBesideHomeFliesOverAtItsOwnHeight() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    ControlCommand command = rth.decide(new TestDrone(new Vector3D(0.6, 0, 2)), DT);

    assertEquals(Phase.RETURN, rth.phase());
    assertEquals(HOVER_FORCE, upForce(command), 1e-9, "no climb, no sink");
    assertTrue(command.direction().x() < 0, "slides over home");
  }

  @Test
  public void theConeNeverMakesAHighDroneSink() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    ControlCommand command = rth.decide(new TestDrone(new Vector3D(1, 0, 10)), DT);

    assertEquals(Phase.RETURN, rth.phase());
    assertEquals(HOVER_FORCE, upForce(command), 1e-9, "keeps its 10 m until over home");
  }

  @Test
  public void itStartsDescendingOnceOverHomeAndKeepsDescending() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    TestDrone drone = new TestDrone(new Vector3D(30, 0, 15));
    rth.decide(drone, DT);
    assertEquals(Phase.RETURN, rth.phase());

    drone.teleport(new Vector3D(0.3, 0.3, 15), new Vector3D(0.3, 0, 0));
    rth.decide(drone, DT);
    assertEquals(Phase.DESCEND, rth.phase());

    drone.teleport(new Vector3D(6, 0, 10), Vector3D.ZERO);
    ControlCommand command = rth.decide(drone, DT);
    assertEquals(Phase.DESCEND, rth.phase(), "pushed away by wind, it does not climb back");
    assertTrue(command.direction().x() < 0, "but it steers back over home");
  }

  @Test
  public void itDescendsFastAboveThreeMetresAndSlowlyBelow() {
    // Sinking at exactly the wanted speed leaves no speed error, so the drone is asked for
    // exactly its weight. Any other wanted speed changes the force.
    double fast = -ReturnToHomeController.FAST_DESCENT_SPEED;
    double slow = -ReturnToHomeController.LANDING_SPEED;
    double at = ReturnToHomeController.SLOW_DOWN_HEIGHT;

    assertEquals(HOVER_FORCE, upForce(firstDescentCommand(at + 0.01, fast)), 1e-9);
    assertEquals(HOVER_FORCE, upForce(firstDescentCommand(at, slow)), 1e-9);
    assertEquals(HOVER_FORCE, upForce(firstDescentCommand(0.2, slow)), 1e-9);
    assertNotEquals(HOVER_FORCE, upForce(firstDescentCommand(at, fast)), 1e-3);
    assertNotEquals(HOVER_FORCE, upForce(firstDescentCommand(at + 0.01, slow)), 1e-3);
  }

  private static ControlCommand firstDescentCommand(double height, double verticalSpeed) {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    ControlCommand command =
        rth.decide(new TestDrone(new Vector3D(0, 0, height), new Vector3D(0, 0, verticalSpeed)),
            DT);
    assertEquals(Phase.DESCEND, rth.phase());
    return command;
  }

  @Test
  public void theDescentSpeedDoesNotDependOnThePositionGain() {
    // A soft gain, and a stiff one with room above the usual 2 m/s vertical limit, so a wrong
    // aim is not hidden by the speed limit.
    ControlGains soft = new ControlGains(0.5, 3, 1, 5, 2, Math.toRadians(30));
    ControlGains stiff = new ControlGains(2.5, 3, 1, 5, 6, Math.toRadians(30));
    for (ControlGains gains : new ControlGains[] {soft, stiff}) {
      ReturnToHomeController rth = new ReturnToHomeController(HOME, 15, gains);
      ControlCommand command = rth.decide(
          new TestDrone(new Vector3D(0, 0, 10), new Vector3D(0, 0, -2)), DT);

      assertEquals(HOVER_FORCE, upForce(command), 1e-9, "kp " + gains.positionGain());
    }
  }

  @Test
  public void itsTargetIsTheGroundBelowHomeWhoseHeightIsIgnored() {
    Vector3D home = new Vector3D(5, 6, 10);
    ReturnToHomeController rth = new ReturnToHomeController(home);

    assertEquals(Optional.of(new Vector3D(5, 6, 0)), rth.target());
    rth.decide(new TestDrone(new Vector3D(5, 6, 2)), DT);
    assertEquals(Phase.DESCEND, rth.phase(), "z of home is ignored");
  }

  @Test
  public void anInactiveDroneGetsMotorsOffAndDoesNotStartTheReturn() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    TestDrone drone = new TestDrone(new Vector3D(30, 0, 2));
    drone.setActive(false);

    assertSame(ControlCommand.IDLE, rth.decide(drone, DT));
    assertNull(rth.phase());

    drone.teleport(new Vector3D(0, 0, 15), Vector3D.ZERO);
    drone.setActive(true);
    rth.decide(drone, DT);
    assertEquals(Phase.DESCEND, rth.phase(), "starts from where it is when it wakes up");
    assertEquals(0, drone.changes(), "the controller never changes the drone");
  }

  @Test
  public void resetStartsTheReturnOver() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    TestDrone drone = new TestDrone(new Vector3D(0, 0, 15), new Vector3D(0, 0, -1));
    for (int i = 0; i < 50; i++) {
      rth.decide(drone, DT);
    }
    assertEquals(Phase.DESCEND, rth.phase());

    rth.reset();
    assertNull(rth.phase());
    TestDrone next = new TestDrone(new Vector3D(30, 0, 2), new Vector3D(1, 0, 0));
    ControlCommand afterReset = rth.decide(next, DT);
    assertEquals(Phase.CLIMB, rth.phase());
    ControlCommand fresh = new ReturnToHomeController(HOME)
        .decide(new TestDrone(new Vector3D(30, 0, 2), new Vector3D(1, 0, 0)), DT);
    assertEquals(fresh, afterReset, "the integral is forgotten too");
  }

  @Test
  public void hasArrivedOnlyOnceTheDroneHasLanded() {
    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    Quadcopter landed = quadcopter();
    Quadcopter crashed = quadcopter();
    assertFalse(rth.hasArrived(landed), "idle");

    landed.takeOff();
    landed.climbComplete();
    assertFalse(rth.hasArrived(landed), "flying");
    landed.onGroundContact(0.5);
    assertTrue(rth.hasArrived(landed));

    crashed.takeOff();
    crashed.climbComplete();
    crashed.onGroundContact(10);
    assertFalse(rth.hasArrived(crashed), "a crash is not an arrival");
  }

  @Test
  public void itHasArrivedOnlyWhenLandedWithinOneMetreOfHome() {
    ReturnToHomeController rth = new ReturnToHomeController(new Vector3D(5, 6, 10));

    assertFalse(rth.hasArrived(landedAt(new Vector3D(105, 6, 0))), "parked 100 m away");
    assertTrue(rth.hasArrived(landedAt(new Vector3D(6, 6, 0))), "exactly 1 m away");
    assertTrue(rth.hasArrived(landedAt(new Vector3D(5.5, 6.5, 0))), "home's height is ignored");
    assertFalse(rth.hasArrived(landedAt(new Vector3D(6.01, 6, 0))), "just over 1 m away");
    assertEquals(1, ReturnToHomeController.ARRIVAL_DISTANCE, 0);
  }

  private static Quadcopter landedAt(Vector3D position) {
    Quadcopter drone = quadcopter(position);
    drone.takeOff();
    drone.climbComplete();
    drone.onGroundContact(0.5);
    assertTrue(drone.isLanded());
    return drone;
  }

  @Test
  public void aDroneStillTakingOffStaysInTheClimbUntilItIsFlying() {
    ReturnToHomeController overHome = new ReturnToHomeController(HOME);
    Quadcopter low = quadcopter(new Vector3D(0, 0, 2));
    low.takeOff();
    ControlCommand command = overHome.decide(low, DT);
    assertEquals(Phase.CLIMB, overHome.phase(), "not down to the ground while taking off");
    assertEquals(HOVER_FORCE, upForce(command), 1e-9, "holds where it is");
    assertEquals(Vector3D.UP, command.direction());
    low.climbComplete();
    overHome.decide(low, DT);
    assertEquals(Phase.DESCEND, overHome.phase());

    ReturnToHomeController far = new ReturnToHomeController(HOME);
    Quadcopter high = quadcopter(new Vector3D(30, 0, 15));
    high.takeOff();
    far.decide(high, DT);
    assertEquals(Phase.CLIMB, far.phase(), "already at cruise, but still taking off");
    high.climbComplete();
    far.decide(high, DT);
    assertEquals(Phase.RETURN, far.phase());
  }

  private static Quadcopter quadcopter() {
    return quadcopter(Vector3D.ZERO);
  }

  private static Quadcopter quadcopter(Vector3D position) {
    return new Quadcopter("q", 1.5, 30, 0.3, new DragArea(0.02, 0.05), position);
  }

  @Test
  public void keepsItsSettings() {
    ReturnToHomeController rth = new ReturnToHomeController(new Vector3D(1, 2, 3));
    assertEquals(new Vector3D(1, 2, 3), rth.getHome());
    assertEquals(15, rth.getReturnAltitude(), 0);
    assertEquals(15, ReturnToHomeController.DEFAULT_RETURN_ALTITUDE, 0);
    assertEquals(3, ReturnToHomeController.CONE_SLOPE, 0);
    assertSame(ControlGains.DEFAULT, rth.getGains());
    assertNull(rth.phase(), "nothing happens before the first step");

    ControlGains gains = new ControlGains(2, 4, 0.5, 4, 1.5, Math.toRadians(20));
    ReturnToHomeController custom = new ReturnToHomeController(HOME, 42.5, gains);
    assertEquals(42.5, custom.getReturnAltitude(), 0);
    assertSame(gains, custom.getGains());
  }

  @Test
  public void rejectsInvalidArguments() {
    assertThrows(NullPointerException.class, () -> new ReturnToHomeController(null));
    for (double bad : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
      assertThrows(IllegalArgumentException.class,
          () -> new ReturnToHomeController(HOME, bad, ControlGains.DEFAULT), "" + bad);
    }
    assertThrows(NullPointerException.class, () -> new ReturnToHomeController(HOME, 15, null));

    ReturnToHomeController rth = new ReturnToHomeController(HOME);
    TestDrone drone = new TestDrone(new Vector3D(30, 0, 2));
    assertThrows(NullPointerException.class, () -> rth.decide(null, DT));
    assertThrows(IllegalArgumentException.class, () -> rth.decide(drone, 0));
    assertThrows(IllegalArgumentException.class, () -> rth.decide(drone, Double.NaN));
    assertNull(rth.phase(), "a rejected call does not start the return");
    assertThrows(NullPointerException.class, () -> rth.hasArrived(null));
  }
}
