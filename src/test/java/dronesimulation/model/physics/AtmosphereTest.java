package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link StandardAtmosphere} and {@link UniformAtmosphere}.
 */
public class AtmosphereTest {

  private static final double EPS = 1e-12;

  private final StandardAtmosphere standard = new StandardAtmosphere();

  @Test
  public void standardHasSeaLevelDensityAtTheGround() {
    assertEquals(1.225, standard.densityAt(0), EPS);
    assertEquals(StandardAtmosphere.SEA_LEVEL_DENSITY, standard.getSeaLevelDensity(), 0);
    assertEquals(StandardAtmosphere.SCALE_HEIGHT, standard.getScaleHeight(), 0);
  }

  @Test
  public void standardFallsByAFactorOfEOverOneScaleHeight() {
    assertEquals(1.225 / Math.E, standard.densityAt(8500), EPS);
  }

  @Test
  public void standardIsAboutElevenPercentThinnerAtOneKilometre() {
    double ratio = standard.densityAt(1000) / standard.densityAt(0);

    assertEquals(Math.exp(-1000.0 / 8500), ratio, EPS);
    assertEquals(0.889, ratio, 0.001);
  }

  @Test
  public void standardGetsThinnerAsAltitudeGrows() {
    double previous = standard.densityAt(0);
    for (int altitude = 100; altitude <= 10_000; altitude += 100) {
      double current = standard.densityAt(altitude);
      assertTrue(current < previous, "density must fall at " + altitude + " m");
      previous = current;
    }
  }

  @Test
  public void standardTreatsBelowGroundAsGroundLevel() {
    assertEquals(standard.densityAt(0), standard.densityAt(-5), 0);
  }

  @Test
  public void standardAcceptsCustomValues() {
    StandardAtmosphere custom = new StandardAtmosphere(1.0, 1000);

    assertEquals(1.0, custom.densityAt(0), EPS);
    assertEquals(1.0 / Math.E, custom.densityAt(1000), EPS);
  }

  @Test
  public void standardRejectsInvalidSettings() {
    assertThrows(IllegalArgumentException.class, () -> new StandardAtmosphere(0, 8500));
    assertThrows(IllegalArgumentException.class, () -> new StandardAtmosphere(-1, 8500));
    assertThrows(IllegalArgumentException.class, () -> new StandardAtmosphere(Double.NaN, 8500));
    assertThrows(IllegalArgumentException.class, () -> new StandardAtmosphere(1.225, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new StandardAtmosphere(1.225, Double.POSITIVE_INFINITY));
  }

  @Test
  public void standardRejectsAnAltitudeThatIsNotFinite() {
    assertThrows(IllegalArgumentException.class, () -> standard.densityAt(Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> standard.densityAt(Double.POSITIVE_INFINITY));
  }

  @Test
  public void uniformIsTheSameAtEveryAltitude() {
    UniformAtmosphere uniform = new UniformAtmosphere(1.1);

    assertEquals(1.1, uniform.densityAt(-10), 0);
    assertEquals(1.1, uniform.densityAt(0), 0);
    assertEquals(1.1, uniform.densityAt(5000), 0);
  }

  @Test
  public void uniformAllowsAVacuum() {
    assertEquals(0, new UniformAtmosphere(0).densityAt(100), 0);
  }

  @Test
  public void uniformRejectsInvalidDensity() {
    assertThrows(IllegalArgumentException.class, () -> new UniformAtmosphere(-0.1));
    assertThrows(IllegalArgumentException.class, () -> new UniformAtmosphere(Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> new UniformAtmosphere(Double.POSITIVE_INFINITY));
  }
}
