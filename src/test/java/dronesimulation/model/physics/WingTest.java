package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Wing}: the lift curve, the stall, induced drag and the stall speed, checked
 * against their formulas.
 */
public class WingTest {

  private static final double EPS = 1e-12;
  private static final double STALL = Math.toRadians(14);

  /** A 2 kg foam-trainer wing: 0.30 m², aspect ratio 6, stalls at 14 degrees. */
  private static final Wing TRAINER = new Wing(0.30, 6, STALL, 0.8);

  @Test
  public void liftSlopeFollowsLiftingLineTheory() {
    // 2 pi * 6 / (6 + 2) = 1.5 pi
    assertEquals(1.5 * Math.PI, TRAINER.liftSlope(), EPS);
    Wing endless = new Wing(1, 1e6, STALL, 1);
    assertEquals(2 * Math.PI, endless.liftSlope(), 1e-4, "a very long wing nears 2 pi");
  }

  @Test
  public void liftGrowsInAStraightLineUpToTheStall() {
    double slope = 1.5 * Math.PI;
    assertEquals(0, TRAINER.liftCoefficient(0), EPS);
    assertEquals(slope * Math.toRadians(5), TRAINER.liftCoefficient(Math.toRadians(5)), EPS);
    assertEquals(slope * STALL, TRAINER.liftCoefficient(STALL), EPS);
    assertEquals(slope * STALL, TRAINER.maxLiftCoefficient(), EPS);
    assertEquals(1.1514, TRAINER.maxLiftCoefficient(), 1e-4);
  }

  @Test
  public void pastTheStallLiftDropsThenFallsToZeroAtNinetyDegrees() {
    double max = TRAINER.maxLiftCoefficient();
    assertEquals(0.6 * max, TRAINER.liftCoefficient(STALL + 1e-12), 1e-9, "just past the stall");
    double halfway = (STALL + Math.PI / 2) / 2;
    assertEquals(0.3 * max, TRAINER.liftCoefficient(halfway), 1e-9);
    assertEquals(0, TRAINER.liftCoefficient(Math.PI / 2), EPS);
    assertEquals(0, TRAINER.liftCoefficient(Math.toRadians(120)), EPS, "flying tail first");
    assertEquals(0, TRAINER.liftCoefficient(Math.PI), EPS);
    assertTrue(TRAINER.liftCoefficient(STALL + 0.01) < TRAINER.liftCoefficient(STALL - 0.01));
  }

  @Test
  public void inducedDragGrowsWithTheSquareOfLift() {
    // 0.5^2 / (pi * 0.8 * 6)
    assertEquals(0.25 / (Math.PI * 4.8), TRAINER.inducedDragCoefficient(0.5), EPS);
    assertEquals(4 * TRAINER.inducedDragCoefficient(0.5), TRAINER.inducedDragCoefficient(1), EPS);
    assertEquals(0, TRAINER.inducedDragCoefficient(0), EPS);
  }

  @Test
  public void stallSpeedIsTheSlowestLevelFlight() {
    // sqrt(2 * 2 * 9.81 / (1.225 * 0.30 * 1.1514)) = 9.63 m/s
    double expected = Math.sqrt(2 * 2 * 9.81 / (1.225 * 0.30 * TRAINER.maxLiftCoefficient()));
    assertEquals(expected, TRAINER.stallSpeed(2, 1.225), EPS);
    assertEquals(9.63, TRAINER.stallSpeed(2, 1.225), 0.005);
    assertTrue(TRAINER.stallSpeed(2, 1.0) > TRAINER.stallSpeed(2, 1.225), "thinner air");
    assertTrue(TRAINER.stallSpeed(3, 1.225) > TRAINER.stallSpeed(2, 1.225), "heavier");
  }

  @Test
  public void noneGivesNoLiftAndHasNoStallSpeed() {
    assertFalse(Wing.NONE.hasLift());
    assertTrue(TRAINER.hasLift());
    assertEquals(0, Wing.NONE.liftSlope(), EPS);
    assertEquals(0, Wing.NONE.maxLiftCoefficient(), EPS);
    assertEquals(0, Wing.NONE.liftCoefficient(0.2), EPS);
    assertEquals(0, Wing.NONE.inducedDragCoefficient(1), EPS);
    IllegalStateException e =
        assertThrows(IllegalStateException.class, () -> Wing.NONE.stallSpeed(2, 1.225));
    assertEquals("A body without a wing has no stall speed", e.getMessage());
  }

  @Test
  public void rejectsAnAngleOfAttackOutsideZeroToPi() {
    for (double bad : new double[] {-0.01, Math.PI + 0.01, Double.NaN}) {
      IllegalArgumentException e =
          assertThrows(IllegalArgumentException.class, () -> TRAINER.liftCoefficient(bad));
      assertEquals("Angle of attack must be from 0 to pi but was " + bad, e.getMessage());
    }
  }

  @Test
  public void stallSpeedRejectsABadMassOrDensity() {
    IllegalArgumentException mass =
        assertThrows(IllegalArgumentException.class, () -> TRAINER.stallSpeed(0, 1.225));
    assertEquals("Mass must be positive and finite but was 0.0", mass.getMessage());
    IllegalArgumentException density = assertThrows(IllegalArgumentException.class,
        () -> TRAINER.stallSpeed(2, Double.POSITIVE_INFINITY));
    assertEquals("Density must be positive and finite but was Infinity", density.getMessage());
  }

  @Test
  public void rejectsBadValues() {
    IllegalArgumentException area = assertThrows(IllegalArgumentException.class,
        () -> new Wing(-0.3, 6, STALL, 0.8));
    assertEquals("Area must be finite and not negative but was -0.3", area.getMessage());
    IllegalArgumentException notANumber = assertThrows(IllegalArgumentException.class,
        () -> new Wing(0.3, Double.NaN, STALL, 0.8));
    assertEquals("Aspect ratio must be finite and not negative but was NaN",
        notANumber.getMessage());
    IllegalArgumentException endless = assertThrows(IllegalArgumentException.class,
        () -> new Wing(Double.POSITIVE_INFINITY, 6, STALL, 0.8));
    assertEquals("Area must be finite and not negative but was Infinity", endless.getMessage());
    assertThrows(IllegalArgumentException.class, () -> new Wing(0.3, 6, -STALL, 0.8));
    assertThrows(IllegalArgumentException.class, () -> new Wing(0.3, 6, STALL, -0.1));
    IllegalArgumentException stall = assertThrows(IllegalArgumentException.class,
        () -> new Wing(0.3, 6, Math.PI / 2, 0.8));
    assertEquals("Stall angle must be below pi/2 but was " + Math.PI / 2, stall.getMessage());
    IllegalArgumentException efficiency = assertThrows(IllegalArgumentException.class,
        () -> new Wing(0.3, 6, STALL, 1.01));
    assertEquals("Efficiency must be at most 1 but was 1.01", efficiency.getMessage());
  }

  @Test
  public void acceptsAPerfectlyEfficientWing() {
    assertEquals(1, new Wing(0.30, 6, STALL, 1).efficiency(), EPS);
  }

  @Test
  public void aStalledWingAlsoDragsLikeAFlatPlate() {
    double fiveDegrees = Math.toRadians(5);
    assertEquals(TRAINER.inducedDragCoefficient(TRAINER.liftCoefficient(fiveDegrees)),
        TRAINER.dragCoefficient(fiveDegrees), EPS, "before the stall: induced drag only");
    double max = TRAINER.maxLiftCoefficient();
    assertEquals(max * max / (Math.PI * 0.8 * 6), TRAINER.dragCoefficient(STALL), EPS,
        "at the stall angle itself: not stalled yet");
    double past = STALL + 1e-12;
    double justStalled = 0.6 * max;
    assertEquals(justStalled * justStalled / (Math.PI * 0.8 * 6)
        + 1.2 * Math.sin(STALL) * Math.sin(STALL), TRAINER.dragCoefficient(past), 1e-9);
    assertEquals(1.2, TRAINER.dragCoefficient(Math.PI / 2), EPS, "broadside: a flat plate");
    assertEquals(0, TRAINER.dragCoefficient(Math.PI), 1e-12, "edge on again, tail first");
    assertEquals(0, Wing.NONE.dragCoefficient(Math.PI / 2), EPS);
  }

  @Test
  public void rejectsAWingThatIsPartlyZero() {
    double[][] partly = {{0.3, 0, STALL, 0.8}, {0, 6, STALL, 0.8}, {0.3, 6, 0, 0.8},
        {0.3, 6, STALL, 0}, {0, 0, STALL, 0.8}, {0, 0, 0, 0.8}, {0.3, 0, 0, 0}, {0, 6, 0, 0},
        {0, 0, STALL, 0}};
    for (double[] v : partly) {
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> new Wing(v[0], v[1], v[2], v[3]));
      assertEquals("A wing needs a positive area, aspect ratio, stall angle and efficiency, or all"
          + " zero for no wing", e.getMessage());
    }
  }
}
