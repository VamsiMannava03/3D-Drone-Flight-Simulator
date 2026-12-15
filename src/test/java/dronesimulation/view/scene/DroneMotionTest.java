package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import org.junit.jupiter.api.Test;

/** Tests for {@link DroneMotion}. */
public class DroneMotionTest {

  private static final double EPS = 1e-9;

  private static DroneSnapshot drone(String type, boolean crashed, Vector3D position,
      Vector3D velocity, Vector3D thrust) {
    return new DroneSnapshot("d", type, crashed ? "CRASHED" : "FLYING", !crashed, crashed,
        position, velocity, thrust, 0.5, 1, 0.3, 1.5, Vector3D.ZERO, null);
  }

  private static DroneSnapshot quad(Vector3D position, Vector3D velocity, Vector3D thrust) {
    return drone("Quadcopter", false, position, velocity, thrust);
  }

  @Test
  public void keepsATrailOfPointsHalfAMetreApart() {
    DroneMotion motion = new DroneMotion(0xFF0000);
    assertEquals(0xFF0000, motion.colour());
    for (int i = 0; i <= 20; i++) {
      motion.update(quad(new Vector3D(i * 0.1, 0, 5), Vector3D.ZERO, Vector3D.ZERO), 0.01);
    }
    // 0, 0.6, 1.2 and 1.8 m: each new point is more than 0.5 m from the last
    assertEquals(4, motion.trail().size());
    assertArrayEquals(new double[] {0.6, 0, 5}, motion.trail().get(1), 1e-9);
  }

  @Test
  public void theTrailDropsItsOldestPoints() {
    DroneMotion motion = new DroneMotion(0);
    for (int i = 0; i < DroneMotion.TRAIL_POINTS + 5; i++) {
      motion.update(quad(new Vector3D(i, 0, 5), Vector3D.ZERO, Vector3D.ZERO), 0.01);
    }
    assertEquals(DroneMotion.TRAIL_POINTS, motion.trail().size());
    assertEquals(5, motion.trail().get(0)[0], EPS);
  }

  @Test
  public void aQuadTiltsTowardsItsThrustAndSpinsItsRotors() {
    DroneMotion motion = new DroneMotion(0);
    Vector3D thrust = new Vector3D(3, 0, 4);
    for (int i = 0; i < 200; i++) {
      motion.update(quad(new Vector3D(0, 0, 5), Vector3D.ZERO, thrust), 0.05);
    }
    assertArrayEquals(new double[] {0.6, 0, 0.8}, motion.up(), 1e-6);
    assertEquals(28 + 5 * 2.2, motion.rotorRate(), 1e-6);
    assertTrue(motion.rotorAngle() > 0);
  }

  @Test
  public void aCrashedDroneTipsOverAndItsRotorsStop() {
    DroneMotion motion = new DroneMotion(0);
    for (int i = 0; i < 300; i++) {
      motion.update(drone("Quadcopter", true, Vector3D.ZERO, new Vector3D(5, 0, 0),
          new Vector3D(0, 0, 20)), 0.05);
    }
    assertTrue(motion.up()[0] > 0.8, "it lies on its side");
    assertEquals(0, motion.rotorRate(), 1e-6);
    assertEquals(0, motion.yaw(), EPS);
  }

  @Test
  public void itTurnsToFaceWhereItFlies() {
    DroneMotion motion = new DroneMotion(0);
    for (int i = 0; i < 400; i++) {
      motion.update(quad(Vector3D.ZERO, new Vector3D(0, 3, 0), new Vector3D(0, 0, 15)), 0.05);
    }
    assertEquals(Math.PI / 2, motion.yaw(), 1e-6);
  }

  @Test
  public void aSlowDroneKeepsItsHeading() {
    DroneMotion motion = new DroneMotion(0);
    motion.update(quad(Vector3D.ZERO, new Vector3D(0, 0.5, 0), Vector3D.ZERO), 0.05);
    assertEquals(0, motion.yaw(), EPS);
  }

  @Test
  public void aPlaneBanksIntoATurnAndPitchesWithItsClimb() {
    DroneMotion motion = new DroneMotion(0);
    for (int i = 0; i < 50; i++) {
      double a = i * 0.05;
      Vector3D velocity = new Vector3D(10 * Math.cos(a), 10 * Math.sin(a), 2);
      motion.update(drone("FixedWing", false, Vector3D.ZERO, velocity, new Vector3D(5, 0, 0)),
          0.05);
    }
    float[] model = motion.model(drone("FixedWing", false, new Vector3D(1, 2, 3), Vector3D.ZERO,
        Vector3D.ZERO));
    assertEquals(1, model[12], 1e-5);
    assertEquals(2, model[13], 1e-5);
    assertEquals(3 + 0.14 * DroneMotion.PLANE_SCALE, model[14], 1e-5);
    assertArrayEquals(new double[] {0, 0, 1}, motion.up(), 1e-6);
  }

  @Test
  public void aCrashedPlaneRollsOver() {
    DroneMotion motion = new DroneMotion(0);
    for (int i = 0; i < 300; i++) {
      motion.update(drone("FixedWing", true, Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO), 0.05);
    }
    float[] model = motion.model(drone("FixedWing", true, Vector3D.ZERO, Vector3D.ZERO,
        Vector3D.ZERO));
    // rolled 1.2 rad about its nose: the wing's z axis leans towards -y
    assertEquals(-Math.sin(1.2) * DroneMotion.PLANE_SCALE, model[9], 1e-4);
  }

  @Test
  public void theQuadModelSitsAtItsVisualCentre() {
    DroneSnapshot d = quad(new Vector3D(1, 2, 3), Vector3D.ZERO, Vector3D.ZERO);
    float[] model = new DroneMotion(0).model(d);
    double[] centre = DroneMotion.visualCentre(d);
    assertArrayEquals(new double[] {1, 2, 3 + 0.08 * DroneMotion.QUAD_SCALE}, centre, EPS);
    assertEquals(centre[2], model[14], 1e-5);
    assertEquals(DroneMotion.QUAD_SCALE, model[10], 1e-5);
  }

  @Test
  public void aFollowingCameraLooksAShortWayAheadOfTheDrone() {
    DroneSnapshot still = quad(new Vector3D(1, 2, 3), Vector3D.ZERO, Vector3D.ZERO);
    assertArrayEquals(DroneMotion.visualCentre(still), DroneMotion.leadPoint(still), EPS);
    DroneSnapshot slow = quad(new Vector3D(1, 2, 3), new Vector3D(2, 0, -5), Vector3D.ZERO);
    double[] centre = DroneMotion.visualCentre(slow);
    double[] lead = DroneMotion.leadPoint(slow);
    assertEquals(centre[0] + 2 * DroneMotion.LOOK_AHEAD, lead[0], EPS);
    assertEquals(centre[1], lead[1], EPS);
    assertEquals(centre[2], lead[2], EPS); // climbing or sinking does not tilt the view
    DroneSnapshot fast = quad(new Vector3D(0, 0, 3), new Vector3D(0, 40, 0), Vector3D.ZERO);
    assertEquals(DroneMotion.MAX_LEAD, DroneMotion.leadPoint(fast)[1], EPS);
  }

  @Test
  public void tellsTheKindsApart() {
    DroneSnapshot hex = drone("Hexacopter", false, Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO);
    DroneSnapshot quad = quad(Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO);
    assertTrue(DroneMotion.isHex(hex));
    assertFalse(DroneMotion.isPlane(hex));
    assertSame(DroneModels.HEX_MOTORS, DroneMotion.motorsOf(hex));
    assertSame(DroneModels.QUAD_MOTORS, DroneMotion.motorsOf(quad));
    assertTrue(DroneMotion.isPlane(drone("FixedWing", false, Vector3D.ZERO, Vector3D.ZERO,
        Vector3D.ZERO)));
    assertTrue(DroneMotion.isPlane(drone("FixedWingDrone", false, Vector3D.ZERO, Vector3D.ZERO,
        Vector3D.ZERO)));
    assertFalse(DroneMotion.isPlane(quad));
  }

  @Test
  public void wrapsAnglesIntoMinusPiToPi() {
    assertEquals(0, DroneMotion.wrapAngle(2 * Math.PI), EPS);
    assertEquals(-Math.PI / 2, DroneMotion.wrapAngle(3 * Math.PI / 2), EPS);
    assertEquals(Math.PI / 2, DroneMotion.wrapAngle(-3 * Math.PI / 2), EPS);
  }

  @Test
  public void upReturnsACopy() {
    DroneMotion motion = new DroneMotion(0);
    motion.up()[0] = 5;
    assertArrayEquals(new double[] {0, 0, 1}, motion.up(), EPS);
  }
}
