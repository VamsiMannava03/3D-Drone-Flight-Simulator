package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Quadcopter} and the shared behavior in {@link AbstractDrone}.
 */
public class QuadcopterTest {

  private static final double EPS = 1e-12;
  private static final DragArea DRAG = new DragArea(0.02, 0.05);
  private static final Vector3D START = new Vector3D(1, 2, 0);

  private final Quadcopter drone = new Quadcopter("q1", 1.5, 30, 0.3, DRAG, START);

  private Quadcopter flying() {
    drone.takeOff();
    drone.climbComplete();
    return drone;
  }

  @Test
  public void keepsItsSpecifications() {
    assertEquals("q1", drone.getId());
    assertEquals(1.5, drone.getMass(), 0);
    assertEquals(30, drone.getMaxThrust(), 0);
    assertEquals(0.3, drone.getRadius(), 0);
    assertSame(DRAG, drone.getDragArea());
    assertEquals(START, drone.getPosition());
  }

  @Test
  public void startsIdleAtRestWithMotorsOff() {
    assertSame(IdleState.INSTANCE, drone.getState());
    assertFalse(drone.isActive());
    assertEquals(Vector3D.ZERO, drone.getVelocity());
    assertEquals(0, drone.getThrottle(), 0);
    assertEquals(Vector3D.UP, drone.getThrustDirection());
    assertEquals(1.0, drone.getBatteryLevel(), 0);
    assertEquals(Vector3D.ZERO, drone.ownForces());
  }

  @Test
  public void rejectsInvalidSpecifications() {
    assertThrows(NullPointerException.class, () -> new Quadcopter(null, 1, 1, 1, DRAG, START));
    assertThrows(IllegalArgumentException.class, () -> new Quadcopter(" ", 1, 1, 1, DRAG, START));
    assertThrows(IllegalArgumentException.class, () -> new Quadcopter("q", -1, 1, 1, DRAG, START));
    assertThrows(IllegalArgumentException.class, () -> new Quadcopter("q", 1, 0, 1, DRAG, START));
    assertThrows(IllegalArgumentException.class,
        () -> new Quadcopter("q", 1, 1, Double.NaN, DRAG, START));
    assertThrows(NullPointerException.class, () -> new Quadcopter("q", 1, 1, 1, null, START));
    assertThrows(NullPointerException.class, () -> new Quadcopter("q", 1, 1, 1, DRAG, null));
  }

  @Test
  public void thrustIsDirectionTimesThrottleTimesMaxThrust() {
    drone.setThrottle(0.5);
    drone.setThrustDirection(new Vector3D(3, 0, 4));
    assertEquals(1, drone.getThrustDirection().magnitude(), EPS);
    Vector3D thrust = drone.ownForces();
    assertEquals(9, thrust.x(), EPS);
    assertEquals(0, thrust.y(), EPS);
    assertEquals(12, thrust.z(), EPS);
    assertEquals(thrust, drone.getThrust());
  }

  @Test
  public void theNosePointsAlongTheThrust() {
    assertEquals(Vector3D.UP, drone.getNoseDirection());
    drone.setThrustDirection(new Vector3D(3, 0, 4));
    assertEquals(drone.getThrustDirection(), drone.getNoseDirection());
  }

  @Test
  public void hugeThrustDirectionsStayUnitLength() {
    drone.setThrustDirection(new Vector3D(1e308, 0, 0));
    assertEquals(1, drone.getThrustDirection().x(), EPS);
  }

  @Test
  public void rejectsInvalidControls() {
    assertThrows(IllegalArgumentException.class, () -> drone.setThrottle(-0.1));
    assertThrows(IllegalArgumentException.class, () -> drone.setThrottle(1.1));
    assertThrows(IllegalArgumentException.class, () -> drone.setThrottle(Double.NaN));
    assertThrows(NullPointerException.class, () -> drone.setThrustDirection(null));
    assertThrows(IllegalArgumentException.class, () -> drone.setThrustDirection(Vector3D.ZERO));
    assertThrows(NullPointerException.class, () -> drone.setPosition(null));
    assertThrows(NullPointerException.class, () -> drone.setVelocity(null));
  }

  @Test
  public void updateValidatesTheTimeStep() {
    drone.update(0.01);
    assertThrows(IllegalArgumentException.class, () -> drone.update(0));
    assertThrows(IllegalArgumentException.class, () -> drone.update(Double.POSITIVE_INFINITY));
  }

  @Test
  public void isActiveOnlyWhileInTheAir() {
    drone.takeOff();
    assertTrue(drone.isActive());
    drone.climbComplete();
    assertTrue(drone.isActive());
    drone.land();
    assertTrue(drone.isActive());
    drone.onGroundContact(1);
    assertFalse(drone.isActive());
    drone.crash();
    assertFalse(drone.isActive());
  }

  @Test
  public void isFlyingOnlyBetweenClimbAndLanding() {
    assertFalse(drone.isFlying());
    drone.takeOff();
    assertFalse(drone.isFlying());
    drone.climbComplete();
    assertTrue(drone.isFlying());
    drone.land();
    assertFalse(drone.isFlying());
  }

  @Test
  public void rejectsIllegalLifecycleActions() {
    assertThrows(IllegalStateException.class, drone::land);
    drone.crash();
    assertThrows(IllegalStateException.class, drone::takeOff);
  }

  @Test
  public void softContactWhileFlyingLandsAndStops() {
    flying().setVelocity(new Vector3D(1, 0, -3));
    drone.onGroundContact(AbstractDrone.SAFE_LANDING_SPEED);
    assertSame(LandedState.INSTANCE, drone.getState());
    assertEquals(Vector3D.ZERO, drone.getVelocity());
  }

  @Test
  public void softContactWhileLandingLands() {
    flying().land();
    drone.onGroundContact(0.5);
    assertSame(LandedState.INSTANCE, drone.getState());
  }

  @Test
  public void hardContactCrashes() {
    flying().onGroundContact(3.01);
    assertSame(CrashedState.INSTANCE, drone.getState());
  }

  @Test
  public void landingOrCrashingTurnsTheThrottleOff() {
    flying().setThrottle(0.4);
    drone.onGroundContact(1);
    assertEquals(0, drone.getThrottle(), "a soft landing");
    assertEquals(Vector3D.ZERO, drone.ownForces());

    Quadcopter hard = new Quadcopter("q2", 1.5, 30, 0.3, DRAG, START);
    hard.takeOff();
    hard.setThrottle(0.4);
    hard.onGroundContact(5);
    assertEquals(0, hard.getThrottle(), "a hard landing");

    Quadcopter hit = new Quadcopter("q3", 1.5, 30, 0.3, DRAG, START);
    hit.takeOff();
    hit.climbComplete();
    hit.setThrottle(0.6);
    hit.crash();
    assertEquals(0, hit.getThrottle(), "a crash in the air");
    assertEquals(Vector3D.ZERO, hit.ownForces());
  }

  @Test
  public void contactIsIgnoredWhenNotDescending() {
    drone.onGroundContact(10);
    assertSame(IdleState.INSTANCE, drone.getState());
    drone.takeOff();
    drone.onGroundContact(0);
    assertSame(TakingOffState.INSTANCE, drone.getState());
  }

  @Test
  public void hardContactWhileTakingOffCrashes() {
    drone.takeOff();
    drone.onGroundContact(AbstractDrone.SAFE_LANDING_SPEED);
    assertSame(TakingOffState.INSTANCE, drone.getState());
    drone.onGroundContact(16.7);
    assertSame(CrashedState.INSTANCE, drone.getState());
  }

  @Test
  public void rejectsInvalidContactSpeed() {
    assertThrows(IllegalArgumentException.class, () -> drone.onGroundContact(-1));
    assertThrows(IllegalArgumentException.class, () -> drone.onGroundContact(Double.NaN));
  }

  @Test
  public void rejectsANullBattery() {
    assertThrows(NullPointerException.class,
        () -> new Quadcopter("q", 1, 1, 1, DRAG, null, START));
  }

  @Test
  public void drainsTheBatteryOnlyWhileActive() {
    // 1 Wh at 360 W full throttle lasts 10 s.
    Quadcopter small = new Quadcopter("s", 1.5, 30, 0.3, DRAG, new Battery(1, 360), START);
    small.setThrottle(1);
    small.update(1);
    assertEquals(1.0, small.getBatteryLevel(), 0);
    small.takeOff();
    small.update(1);
    assertEquals(0.9, small.getBatteryLevel(), EPS);
  }

  @Test
  public void anEmptyBatteryCutsThrust() {
    Quadcopter small = new Quadcopter("s", 1.5, 30, 0.3, DRAG, new Battery(1, 360), START);
    small.takeOff();
    small.setThrottle(1);
    small.update(10);
    assertEquals(0, small.getBatteryLevel(), 0);
    assertEquals(Vector3D.ZERO, small.ownForces());
    assertEquals(Vector3D.ZERO, small.getThrust());
  }

  @Test
  public void theShortConstructorUsesTheDefaultBattery() {
    flying().setThrottle(1);
    drone.update(60);
    double used = 1 - drone.getBatteryLevel();
    double expected = DroneType.QUADCOPTER.fullThrottlePower() * 60
        / (DroneType.QUADCOPTER.batteryCapacity() * 3600);
    assertEquals(expected, used, EPS);
  }

  @Test
  public void isTakingOffOnlyWhileClimbing() {
    assertFalse(drone.isTakingOff());
    drone.takeOff();
    assertTrue(drone.isTakingOff());
    drone.climbComplete();
    assertFalse(drone.isTakingOff());
  }

  @Test
  public void isLandedOnlyAfterASafeTouchdown() {
    assertFalse(drone.isLanded());
    flying();
    assertFalse(drone.isLanded());
    drone.onGroundContact(1);
    assertTrue(drone.isLanded());
    drone.crash();
    assertFalse(drone.isLanded());
  }

  @Test
  public void isCrashedOnlyAfterACrash() {
    assertFalse(drone.isCrashed());
    flying().onGroundContact(1);
    assertFalse(drone.isCrashed());
    drone.crash();
    assertTrue(drone.isCrashed());
  }

  @Test
  public void payloadAddsMassUntilReleased() {
    drone.attachPayload(new Payload(0.5));
    assertEquals(2.0, drone.getMass(), EPS);
    assertEquals(0.5, drone.getPayload().orElseThrow().mass(), 0);
    flying().releasePayload();
    assertEquals(1.5, drone.getMass(), 0);
    assertTrue(drone.getPayload().isEmpty());
  }

  @Test
  public void payloadCanOnlyBeAttachedWhileIdleOrLanded() {
    drone.takeOff();
    assertThrows(IllegalStateException.class, () -> drone.attachPayload(new Payload(1)));
    drone.climbComplete();
    assertThrows(IllegalStateException.class, () -> drone.attachPayload(new Payload(1)));
    drone.land();
    assertThrows(IllegalStateException.class, () -> drone.attachPayload(new Payload(1)));
    drone.onGroundContact(1);
    drone.attachPayload(new Payload(1));
    assertEquals(2.5, drone.getMass(), EPS);
  }

  @Test
  public void payloadCanBeReleasedWhileLanding() {
    drone.attachPayload(new Payload(0.5));
    flying().land();
    drone.releasePayload();
    assertTrue(drone.getPayload().isEmpty());
  }

  @Test
  public void refusesToTakeOffWhenTooHeavyToLift() {
    // 1.5 kg + 2 kg weighs 34.3 N against 30 N of thrust.
    drone.attachPayload(new Payload(2));
    IllegalStateException e = assertThrows(IllegalStateException.class, drone::takeOff);
    assertEquals("Drone q1 is too heavy to lift: it weighs 34.3 N but has only 30.0 N of thrust",
        e.getMessage());
    assertSame(IdleState.INSTANCE, drone.getState());
  }

  @Test
  public void refusesToTakeOffWithAnEmptyBattery() {
    for (DroneType type : DroneType.values()) {
      Drone empty = new DroneBuilder(type, "e1").battery(1, 300).build();
      empty.takeOff();
      empty.setThrottle(1);
      empty.update(20); // 1 Wh at 300 W lasts 12 s
      empty.climbComplete();
      empty.onGroundContact(0.5);
      assertTrue(empty.isLanded(), type.name());

      IllegalStateException e = assertThrows(IllegalStateException.class, empty::takeOff);
      assertEquals("Drone e1 cannot take off: its battery is empty", e.getMessage());
      assertTrue(empty.isLanded(), type + " stays on the ground");
    }
  }

  @Test
  public void rejectsInvalidPayloadActions() {
    assertThrows(NullPointerException.class, () -> drone.attachPayload(null));
    assertThrows(IllegalStateException.class, drone::releasePayload);
    drone.attachPayload(new Payload(1));
    assertThrows(IllegalStateException.class, () -> drone.attachPayload(new Payload(1)));
    drone.crash();
    assertThrows(IllegalStateException.class, drone::releasePayload);
  }

  @Test
  public void subclassesCanAddExtraForces() {
    AbstractDrone lifted = new AbstractDrone("w1", 1, 10, 1, DRAG, new Battery(1, 1), START) {
      @Override
      protected Vector3D extraForces() {
        return new Vector3D(0, 0, 2);
      }
    };
    lifted.setThrottle(0.5);
    assertEquals(new Vector3D(0, 0, 7), lifted.ownForces());
    assertEquals(new Vector3D(0, 0, 5), lifted.getThrust());
  }

  @Test
  public void hoversInPlaceWhenThrustMatchesWeight() {
    flying().setThrottle(1.5 * PhysicsConstants.GRAVITY / 30);
    OwnPhysicsEngine engine = new OwnPhysicsEngine(List.of(new Gravity()));
    engine.addBody(drone);
    for (int i = 0; i < 1000; i++) {
      engine.step(PhysicsConstants.TIME_STEP);
    }
    assertEquals(START.z(), drone.getPosition().z(), 1e-6);
  }

  @Test
  public void aDroneAsHeavyAsItsThrustCannotTakeOff() {
    Drone drone = ExactWeight.quadAsHeavyAsItsThrust();
    assertThrows(IllegalStateException.class, drone::takeOff);
  }

  @Test
  public void rejectsAnIdThatStartsWithANewline() {
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "\nq1").build());
  }

  @Test
  public void rejectsAnIdThatStartsWithACarriageReturn() {
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "\rq1").build());
  }
}
