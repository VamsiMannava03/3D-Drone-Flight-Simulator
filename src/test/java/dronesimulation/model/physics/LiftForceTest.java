package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link LiftForce}: lift and induced drag against their formulas, the direction of the
 * lift, airspeed, air density and the stall.
 */
public class LiftForceTest {

  private static final double EPS = 1e-9;
  private static final double RHO = 1.2;
  private static final UniformAtmosphere AIR = new UniformAtmosphere(RHO);
  private static final double STALL = Math.toRadians(14);
  private static final Wing WING = new Wing(0.30, 6, STALL, 0.8);

  /** A body with a wing whose nose is held in a fixed direction. */
  private static final class Winged extends PointMass {
    private final Vector3D nose;

    Winged(Vector3D position, Vector3D velocity, Vector3D nose) {
      super(2, position, velocity);
      this.nose = nose;
    }

    @Override
    public Wing getWing() {
      return WING;
    }

    @Override
    public Vector3D getNoseDirection() {
      return nose;
    }
  }

  /** A nose tilted up from the +x axis by an angle, in degrees. */
  private static Vector3D noseUp(double degrees) {
    double a = Math.toRadians(degrees);
    return new Vector3D(Math.cos(a), 0, Math.sin(a));
  }

  private static Winged flyingEast(double speed, Vector3D nose) {
    return new Winged(Vector3D.ZERO, new Vector3D(speed, 0, 0), nose);
  }

  @Test
  public void bodiesHaveNoWingAndANoseUpByDefault() {
    PointMass plain = new PointMass(2, Vector3D.ZERO, new Vector3D(15, 0, 0));
    assertSame(Wing.NONE, plain.getWing());
    assertEquals(Vector3D.UP, plain.getNoseDirection());
    assertEquals(Vector3D.ZERO, new LiftForce(AIR).compute(plain));
    WindField unread = position -> {
      throw new AssertionError("a body without a wing should not cost a wind lookup");
    };
    assertEquals(Vector3D.ZERO, new LiftForce(AIR, unread).compute(plain));
  }

  @Test
  public void liftAndInducedDragMatchTheirFormulas() {
    Vector3D force = new LiftForce(AIR).compute(flyingEast(15, noseUp(5)));

    // q S = 0.5 * 1.2 * 15^2 * 0.30 = 40.5; C_L = 1.5 pi * 5 deg = 0.41123
    double pressureTimesArea = 0.5 * RHO * 15 * 15 * 0.30;
    double lift = 1.5 * Math.PI * Math.toRadians(5);
    double inducedDrag = lift * lift / (Math.PI * 0.8 * 6);
    assertEquals(pressureTimesArea * lift, force.z(), EPS, "lift, straight up");
    assertEquals(16.655, force.z(), 1e-3);
    assertEquals(-pressureTimesArea * inducedDrag, force.x(), EPS, "induced drag, backwards");
    assertEquals(0, force.y(), EPS);
  }

  @Test
  public void liftIsAtRightAnglesToTheAirflowOnTheNoseSide() {
    // climbing at 30 degrees, nose 5 degrees above the flight path
    Vector3D velocity = new Vector3D(Math.cos(Math.toRadians(30)), 0,
        Math.sin(Math.toRadians(30))).scale(15);
    Winged climbing = new Winged(Vector3D.ZERO, velocity, noseUp(35));
    Vector3D force = new LiftForce(AIR).compute(climbing);

    Vector3D flow = velocity.normalize();
    double pressureTimesArea = 0.5 * RHO * 15 * 15 * 0.30;
    double lift = 1.5 * Math.PI * Math.toRadians(5);
    Vector3D liftPart = force.subtract(flow.scale(force.dot(flow)));
    double inducedDrag = lift * lift / (Math.PI * 0.8 * 6);
    assertEquals(-pressureTimesArea * inducedDrag, force.dot(flow), EPS);
    assertEquals(pressureTimesArea * lift, liftPart.magnitude(), EPS);
    assertTrue(liftPart.dot(noseUp(35)) > 0, "on the nose side");
    assertTrue(liftPart.x() < 0 && liftPart.z() > 0, "tilted back with the flight path");
  }

  @Test
  public void tiltingTheNoseSidewaysBanksTheLift() {
    double a = Math.toRadians(5);
    Vector3D noseLeft = new Vector3D(Math.cos(a), Math.sin(a), 0);
    Vector3D force = new LiftForce(AIR).compute(flyingEast(15, noseLeft));

    assertEquals(0.5 * RHO * 15 * 15 * 0.30 * 1.5 * Math.PI * a, force.y(), EPS, "to the left");
    assertEquals(0, force.z(), EPS);
  }

  @Test
  public void aWingFeelsItsAirspeedNotItsGroundSpeed() {
    Vector3D flying = new LiftForce(AIR).compute(flyingEast(15, noseUp(5)));
    assertEquals(16.655, flying.z(), 1e-3);

    Winged stillInAHeadwind = new Winged(Vector3D.ZERO, Vector3D.ZERO, noseUp(5));
    LiftForce headwind = new LiftForce(AIR, new ConstantWind(new Vector3D(-15, 0, 0)));
    assertEquals(flying, headwind.compute(stillInAHeadwind));

    LiftForce tailwind = new LiftForce(AIR, new ConstantWind(new Vector3D(15, 0, 0)));
    assertEquals(Vector3D.ZERO, tailwind.compute(flyingEast(15, noseUp(5))), "no airflow");
  }

  @Test
  public void theWindIsReadWhereTheBodyIs() {
    // a headwind that grows with height: 15 m/s at 100 m, none at the ground
    LiftForce force = new LiftForce(AIR, p -> new Vector3D(-0.15 * p.z(), 0, 0));
    Winged high = new Winged(new Vector3D(0, 0, 100), Vector3D.ZERO, noseUp(5));
    assertEquals(16.655, force.compute(high).z(), 1e-3);
  }

  @Test
  public void liftGrowsWithTheSquareOfAirspeed() {
    LiftForce force = new LiftForce(AIR);
    double slow = force.compute(flyingEast(10, noseUp(5))).z();
    assertTrue(slow > 0);
    assertEquals(4 * slow, force.compute(flyingEast(20, noseUp(5))).z(), EPS);
  }

  @Test
  public void thinnerAirHigherUpGivesLessLift() {
    LiftForce force = new LiftForce(new StandardAtmosphere());
    Winged low = flyingEast(15, noseUp(5));
    Winged high = new Winged(new Vector3D(0, 0, 1000), new Vector3D(15, 0, 0), noseUp(5));

    // e^(-1000 / 8500) = 0.889 of the sea-level lift
    assertEquals(Math.exp(-1000.0 / 8500), force.compute(high).z() / force.compute(low).z(), EPS);
  }

  @Test
  public void aStalledWingLosesLiftAndGainsDrag() {
    LiftForce force = new LiftForce(AIR);
    Vector3D belowForce = force.compute(flyingEast(15, noseUp(13.5)));
    Vector3D aboveForce = force.compute(flyingEast(15, noseUp(14.5)));
    double below = belowForce.z();
    double above = aboveForce.z();

    double slope = 1.5 * Math.PI;
    double expectedBelow = 0.5 * RHO * 15 * 15 * 0.30 * slope * Math.toRadians(13.5);
    double leftToFlat = (90 - 14.5) / (90 - 14.0);
    double expectedAbove = 0.5 * RHO * 15 * 15 * 0.30 * 0.6 * slope * STALL * leftToFlat;
    assertEquals(expectedBelow, below, EPS);
    assertEquals(expectedAbove, above, EPS);
    assertTrue(above < 0.65 * below, "a sudden drop, not a smooth peak");

    // drag: induced at C_L 1.11 (0.082) before; induced at C_L 0.68 plus flat plate after (0.106)
    double liftBelow = slope * Math.toRadians(13.5);
    double liftAbove = 0.6 * slope * STALL * leftToFlat;
    double sine = Math.sin(Math.toRadians(14.5));
    double dragBelow = liftBelow * liftBelow / (Math.PI * 4.8);
    double dragAbove = liftAbove * liftAbove / (Math.PI * 4.8) + 1.2 * sine * sine;
    assertEquals(-0.5 * RHO * 15 * 15 * 0.30 * dragBelow, belowForce.x(), EPS);
    assertEquals(-0.5 * RHO * 15 * 15 * 0.30 * dragAbove, aboveForce.x(), EPS);
    assertTrue(dragAbove > 1.25 * dragBelow);
  }

  @Test
  public void aWingBroadsideToTheAirOnlyDrags() {
    // flying east with the nose straight up: 90 degrees, no lift, flat-plate drag 1.2
    Vector3D force = new LiftForce(AIR).compute(flyingEast(15, Vector3D.UP));
    assertEquals(-0.5 * RHO * 15 * 15 * 0.30 * 1.2, force.x(), EPS);
    assertEquals(0, force.y(), EPS);
    assertEquals(0, force.z(), EPS);
  }

  @Test
  public void nothingWithoutAirflowOrWithTheNoseAlongTheAirflow() {
    LiftForce force = new LiftForce(AIR);
    assertEquals(Vector3D.ZERO, force.compute(new Winged(Vector3D.ZERO, Vector3D.ZERO, noseUp(5))));
    assertEquals(Vector3D.ZERO, force.compute(flyingEast(15, noseUp(0))), "along the airflow");
    assertEquals(0, force.compute(flyingEast(15, noseUp(180))).magnitude(), 1e-12, "tail first");
    Vector3D exactlyBackwards = new Vector3D(-1, 0, 0);
    assertEquals(0, force.compute(flyingEast(15, exactlyBackwards)).magnitude(), 1e-12);
  }

  @Test
  public void onlyTheNoseDirectionMattersNotItsLength() {
    LiftForce force = new LiftForce(AIR);
    Vector3D unit = force.compute(flyingEast(15, noseUp(5)));
    Vector3D longNose = force.compute(flyingEast(15, noseUp(5).scale(1e5)));
    assertEquals(unit.x(), longNose.x(), EPS);
    assertEquals(unit.z(), longNose.z(), EPS);
  }

  @Test
  public void keepsItsAtmosphereAndWind() {
    WindField wind = new ConstantWind(new Vector3D(3, 0, 0));
    LiftForce force = new LiftForce(AIR, wind);
    assertSame(AIR, force.getAtmosphere());
    assertSame(wind, force.getWind());
    assertSame(NoWind.INSTANCE, new LiftForce(AIR).getWind());
  }

  @Test
  public void rejectsNulls() {
    NullPointerException atmosphere =
        assertThrows(NullPointerException.class, () -> new LiftForce(null));
    assertEquals("atmosphere must not be null", atmosphere.getMessage());
    NullPointerException wind =
        assertThrows(NullPointerException.class, () -> new LiftForce(AIR, null));
    assertEquals("wind must not be null", wind.getMessage());
  }
}
