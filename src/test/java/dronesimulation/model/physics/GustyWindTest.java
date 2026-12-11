package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link GustyWind}: determinism, gust statistics, the ground fade and validation.
 */
public class GustyWindTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final double SIGMA_H = 2.0;
  private static final double SIGMA_V = 0.8;
  private static final double TAU = 3.0;
  private static final long SEED = 42;
  private static final SimulationClock NEVER = () -> 0.0;

  private static GustyWind wind(long seed, SimulationClock clock) {
    return new GustyWind(Vector3D.ZERO, SIGMA_H, SIGMA_V, TAU, seed, clock);
  }

  @Test
  public void sameSeedGivesTheSameGusts() {
    GustyWind first = wind(SEED, NEVER);
    GustyWind second = wind(SEED, NEVER);

    for (int i = 0; i <= 1000; i++) {
      assertEquals(first.gustAt(i * DT), second.gustAt(i * DT));
    }
  }

  @Test
  public void differentSeedsGiveDifferentGusts() {
    assertNotEquals(wind(1, NEVER).gustAt(5), wind(2, NEVER).gustAt(5));
  }

  @Test
  public void theGustDoesNotDependOnHowOftenItIsAsked() {
    GustyWind askedEveryStep = wind(SEED, NEVER);
    GustyWind askedOnce = wind(SEED, NEVER);
    for (int i = 0; i < 1000; i++) {
      askedEveryStep.gustAt(i * DT);
      askedEveryStep.gustAt(i * DT); // a second body asking in the same step
    }

    assertEquals(askedOnce.gustAt(10), askedEveryStep.gustAt(10));
  }

  @Test
  public void goingBackInTimeReplaysTheSameGusts() {
    GustyWind wind = wind(SEED, NEVER);
    Vector3D atFive = wind.gustAt(5);
    wind.gustAt(8);

    assertEquals(atFive, wind.gustAt(5));
  }

  @Test
  public void gustsHaveTheRequestedLongRunStatistics() {
    GustyWind wind = wind(SEED, NEVER);
    int samples = 200_000; // 2000 s, about 330 independent gusts per axis
    double[] x = new double[samples];
    double[] z = new double[samples];
    for (int i = 0; i < samples; i++) {
      Vector3D gust = wind.gustAt(i * DT);
      x[i] = gust.x();
      z[i] = gust.z();
    }

    assertEquals(0, mean(x), 0.5);
    assertEquals(0, mean(z), 0.2);
    assertEquals(SIGMA_H, standardDeviation(x), SIGMA_H * 0.1);
    assertEquals(SIGMA_V, standardDeviation(z), SIGMA_V * 0.1);
    // Values tau seconds apart are correlated by exp(-1)
    assertEquals(Math.exp(-1), correlation(x, (int) Math.round(TAU / DT)), 0.06);
  }

  @Test
  public void gustsChangeSmoothlyFromStepToStep() {
    GustyWind wind = wind(SEED, NEVER);
    double shrink = Math.sqrt(1 - Math.exp(-2 * DT / TAU));
    double typicalHorizontal = SIGMA_H * shrink;
    double typicalVertical = SIGMA_V * shrink;
    Vector3D previous = wind.gustAt(0);
    for (int i = 1; i < 100_000; i++) {
      Vector3D current = wind.gustAt(i * DT);
      assertTrue(Math.abs(current.x() - previous.x()) < 6 * typicalHorizontal, "x jump at " + i);
      assertTrue(Math.abs(current.y() - previous.y()) < 6 * typicalHorizontal, "y jump at " + i);
      assertTrue(Math.abs(current.z() - previous.z()) < 6 * typicalVertical, "z jump at " + i);
      previous = current;
    }
  }

  @Test
  public void everyStepTimeMapsToItsOwnSample() {
    assertEquals(29, GustyWind.sampleIndex(0.29));
    assertEquals(28, GustyWind.sampleIndex(0.285));
    assertEquals(0, GustyWind.sampleIndex(0));
    for (long k = 0; k < 100_000; k++) {
      assertEquals(k, GustyWind.sampleIndex(k * DT));
    }
  }

  @Test
  public void stepTimesStayExactInVeryLongRuns() {
    // The old fixed margin (+1e-9) first failed at step 26,214,404, about 72.8 hours in
    for (long k = 26_214_000; k <= 26_215_000; k++) {
      assertEquals(k, GustyWind.sampleIndex(k * DT));
    }
    for (long k = 999_999_000; k <= 1_000_000_000; k++) {
      assertEquals(k, GustyWind.sampleIndex(k * DT));
    }
  }

  @Test
  public void zeroIntensityLeavesOnlyTheBaseWind() {
    Vector3D base = ConstantWind.from(Compass.WEST, 5).velocity();
    GustyWind calm = new GustyWind(base, 0, 0, TAU, SEED, () -> 12.34);

    assertEquals(base, calm.airVelocityAt(new Vector3D(0, 0, 50)));
  }

  @Test
  public void addsTheGustToTheBaseAtTheClockTime() {
    Vector3D base = new Vector3D(5, 0, 0);
    GustyWind wind = new GustyWind(base, SIGMA_H, SIGMA_V, TAU, SEED, () -> 7.0);
    Vector3D gust = wind(SEED, NEVER).gustAt(7.0);

    Vector3D air = wind.airVelocityAt(new Vector3D(0, 0, 100));

    assertEquals(5 + gust.x(), air.x(), 0);
    assertEquals(gust.y(), air.y(), 0);
    assertEquals(gust.z(), air.z(), 0);
  }

  @Test
  public void verticalGustFadesOutNearTheGround() {
    GustyWind wind = wind(SEED, () -> 3.0);
    Vector3D gust = wind.gustAt(3.0);

    assertEquals(0, wind.airVelocityAt(new Vector3D(0, 0, 0)).z(), 0);
    assertEquals(0, wind.airVelocityAt(new Vector3D(0, 0, -2)).z(), 0);
    assertEquals(gust.z() * 0.5, wind.airVelocityAt(new Vector3D(0, 0, 5)).z(), 1e-12);
    assertEquals(gust.z(), wind.airVelocityAt(new Vector3D(0, 0, 10)).z(), 0);
    assertEquals(gust.z(), wind.airVelocityAt(new Vector3D(0, 0, 300)).z(), 0);
    // Horizontal gusts are the same at every height
    assertEquals(gust.x(), wind.airVelocityAt(Vector3D.ZERO).x(), 0);
  }

  @Test
  public void aWholeRunIsRepeatable() {
    assertEquals(driftAfterTenSeconds(), driftAfterTenSeconds());
  }

  private static Vector3D driftAfterTenSeconds() {
    StepClock clock = new StepClock();
    GustyWind wind = new GustyWind(new Vector3D(5, 0, 0), SIGMA_H, SIGMA_V, TAU, SEED, clock);
    PointMass balloon = new PointMass(0.5, new Vector3D(0, 0, 50));
    OwnPhysicsEngine engine = new OwnPhysicsEngine(List.of(new QuadraticDrag(0.1, wind)));
    engine.addBody(balloon);
    for (int i = 0; i < 1000; i++) {
      engine.step(DT);
      clock.advance();
    }
    return balloon.getPosition();
  }

  @Test
  public void exposesItsSettings() {
    StepClock clock = new StepClock();
    Vector3D base = new Vector3D(1, 2, 0);
    GustyWind wind = new GustyWind(base, SIGMA_H, SIGMA_V, TAU, SEED, clock);

    assertSame(base, wind.getBase());
    assertEquals(SIGMA_H, wind.getHorizontalIntensity(), 0);
    assertEquals(SIGMA_V, wind.getVerticalIntensity(), 0);
    assertEquals(TAU, wind.getTimeScale(), 0);
    assertEquals(SEED, wind.getSeed());
  }

  @Test
  public void rejectsInvalidSettings() {
    assertThrows(NullPointerException.class,
        () -> new GustyWind(null, SIGMA_H, SIGMA_V, TAU, SEED, NEVER));
    assertThrows(NullPointerException.class,
        () -> new GustyWind(Vector3D.ZERO, SIGMA_H, SIGMA_V, TAU, SEED, null));
    assertThrows(IllegalArgumentException.class,
        () -> new GustyWind(Vector3D.ZERO, -1, SIGMA_V, TAU, SEED, NEVER));
    assertThrows(IllegalArgumentException.class,
        () -> new GustyWind(Vector3D.ZERO, SIGMA_H, Double.NaN, TAU, SEED, NEVER));
    assertThrows(IllegalArgumentException.class,
        () -> new GustyWind(Vector3D.ZERO, SIGMA_H, SIGMA_V, 0, SEED, NEVER));
    assertThrows(IllegalArgumentException.class,
        () -> new GustyWind(Vector3D.ZERO, SIGMA_H, SIGMA_V, Double.POSITIVE_INFINITY, SEED,
            NEVER));
  }

  @Test
  public void rejectsATimeThatIsNegativeOrNotFinite() {
    GustyWind wind = wind(SEED, NEVER);

    assertThrows(IllegalArgumentException.class, () -> wind.gustAt(-0.01));
    assertThrows(IllegalArgumentException.class, () -> wind.gustAt(Double.NaN));
  }

  private static double mean(double[] values) {
    double sum = 0;
    for (double value : values) {
      sum += value;
    }
    return sum / values.length;
  }

  private static double standardDeviation(double[] values) {
    double mean = mean(values);
    double sum = 0;
    for (double value : values) {
      sum += (value - mean) * (value - mean);
    }
    return Math.sqrt(sum / values.length);
  }

  private static double correlation(double[] values, int lag) {
    double mean = mean(values);
    double variance = standardDeviation(values) * standardDeviation(values);
    double sum = 0;
    for (int i = 0; i + lag < values.length; i++) {
      sum += (values[i] - mean) * (values[i + lag] - mean);
    }
    return sum / (values.length - lag) / variance;
  }

  @Test
  public void sidewaysGustsHaveTheHorizontalStrength() {
    GustyWind wind = wind(SEED, NEVER);
    int samples = 200_000;
    double[] y = new double[samples];
    for (int i = 0; i < samples; i++) {
      y[i] = wind.gustAt(i * DT).y();
    }
    assertEquals(SIGMA_H, standardDeviation(y), SIGMA_H * 0.1);
  }

  @Test
  public void theFirstGustAlongXHasFullStrengthWithNoWarmUp() {
    // well-spread seeds: java.util.Random's first numbers for neighbouring seeds are alike
    java.util.Random seeds = new java.util.Random(1);
    double[] x = new double[4000];
    for (int i = 0; i < x.length; i++) {
      x[i] = wind(seeds.nextLong(), NEVER).gustAt(0).x();
    }
    assertEquals(SIGMA_H, standardDeviation(x), SIGMA_H * 0.1);
  }

  @Test
  public void theFirstGustAlongYHasFullStrengthWithNoWarmUp() {
    // well-spread seeds: java.util.Random's first numbers for neighbouring seeds are alike
    java.util.Random seeds = new java.util.Random(1);
    double[] y = new double[4000];
    for (int i = 0; i < y.length; i++) {
      y[i] = wind(seeds.nextLong(), NEVER).gustAt(0).y();
    }
    assertEquals(SIGMA_H, standardDeviation(y), SIGMA_H * 0.1);
  }
}
