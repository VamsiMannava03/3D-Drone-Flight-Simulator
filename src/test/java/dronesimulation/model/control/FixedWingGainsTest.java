package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.NoWind;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.physics.UniformAtmosphere;
import org.junit.jupiter.api.Test;

/** Tests for {@link FixedWingGains} and {@link AirData}. */
public class FixedWingGainsTest {

  private static final double EPS = 1e-9;

  @Test
  public void theDefaultsSuitASmallTrainer() {
    FixedWingGains gains = FixedWingGains.DEFAULT;
    assertEquals(15, gains.cruiseSpeed(), EPS);
    assertEquals(Math.toRadians(45), gains.maxBankAngle(), EPS);
    assertEquals(3, gains.maxClimbRate(), EPS);
    assertEquals(15, gains.launchHeight(), EPS);
    assertEquals(1.2, gains.courseGain(), EPS);
    assertEquals(0.5, gains.heightGain(), EPS);
    assertEquals(1.5, gains.climbGain(), EPS);
    assertEquals(0.6, gains.speedGain(), EPS);
  }

  @Test
  public void theSmallestCircleGrowsWithTheWind() {
    // (15 + W)^2 / (9.81 tan 45): 22.9 m in calm air, 53.9 m in an 8 m/s wind
    assertEquals(225 / 9.81, FixedWingGains.DEFAULT.minimumRadius(0), EPS);
    assertEquals(23 * 23 / 9.81, FixedWingGains.DEFAULT.minimumRadius(8), EPS);
    FixedWingGains steep =
        new FixedWingGains(15, Math.toRadians(60), 3, 15, 1.2, 0.5, 1.5, 0.6);
    assertEquals(225 / (9.81 * Math.tan(Math.toRadians(60))), steep.minimumRadius(0), EPS);
  }

  @Test
  public void theSmallestCircleRejectsABadWind() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> FixedWingGains.DEFAULT.minimumRadius(-1));
    assertEquals("Wind speed must be finite and not negative but was -1.0", e.getMessage());
    assertThrows(IllegalArgumentException.class,
        () -> FixedWingGains.DEFAULT.minimumRadius(Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> FixedWingGains.DEFAULT.minimumRadius(Double.POSITIVE_INFINITY));
  }

  @Test
  public void rejectsValuesThatAreNotPositiveAndFinite() {
    String[] names = {"Cruise speed", "Max bank angle", "Max climb rate", "Launch height",
        "Course gain", "Height gain", "Climb gain", "Speed gain"};
    for (int i = 0; i < names.length; i++) {
      double[] values = {15, 0.7, 3, 15, 1.2, 0.5, 1.5, 0.6};
      values[i] = i % 3 == 0 ? 0 : i % 3 == 1 ? Double.NaN : Double.POSITIVE_INFINITY;
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> new FixedWingGains(values[0], values[1], values[2], values[3], values[4],
              values[5], values[6], values[7]));
      assertEquals(names[i] + " must be positive and finite but was " + values[i],
          e.getMessage());
    }
  }

  @Test
  public void rejectsABankOfNinetyDegreesOrMore() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new FixedWingGains(15, Math.PI / 2, 3, 15, 1.2, 0.5, 1.5, 0.6));
    assertEquals("Max bank angle must be below pi/2 but was " + Math.PI / 2, e.getMessage());
  }

  @Test
  public void airDataGivesTheAirspeedAndTheDensity() {
    TestPlane plane = new TestPlane(new Vector3D(0, 0, 100))
        .flying(new Vector3D(0, 0, 100), new Vector3D(15, 0, 0));
    AirData headwind =
        new AirData(new UniformAtmosphere(1.1), new ConstantWind(new Vector3D(-5, 0, 0)));
    assertEquals(new Vector3D(20, 0, 0), headwind.airVelocity(plane));
    assertEquals(1.1, headwind.density(plane.getPosition()), EPS);
    assertEquals(new Vector3D(15, 0, 0), AirData.CALM.airVelocity(plane));
    assertSame(NoWind.INSTANCE, AirData.CALM.wind());
    assertEquals(new StandardAtmosphere().densityAt(100),
        AirData.CALM.density(plane.getPosition()), EPS);
  }

  @Test
  public void airDataRejectsNulls() {
    NullPointerException atmosphere = assertThrows(NullPointerException.class,
        () -> new AirData(null, NoWind.INSTANCE));
    assertEquals("atmosphere must not be null", atmosphere.getMessage());
    NullPointerException wind = assertThrows(NullPointerException.class,
        () -> new AirData(new StandardAtmosphere(), null));
    assertEquals("wind must not be null", wind.getMessage());
  }
}
