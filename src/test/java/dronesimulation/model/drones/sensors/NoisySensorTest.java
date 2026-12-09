package dronesimulation.model.drones.sensors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NoisySensor}.
 */
public class NoisySensorTest {

  private final Drone drone = SensorsTest.drone();

  @Test
  public void sameSeedGivesSameReadings() {
    Sensor a = new NoisySensor(Sensors.POSITION, 0.3, new Random(42));
    Sensor b = new NoisySensor(Sensors.POSITION, 0.3, new Random(42));
    for (int i = 0; i < 10; i++) {
      assertEquals(a.read(drone), b.read(drone));
    }
  }

  @Test
  public void addsNoiseWithTheGivenSpread() {
    Sensor gps = new NoisySensor(Sensors.POSITION, 0.3, new Random(1));
    assertNotEquals(drone.getPosition(), gps.read(drone));
    int n = 20_000;
    double[] sum = new double[3];
    double[] sumOfSquares = new double[3];
    double sumXy = 0;
    double sumXz = 0;
    double sumYz = 0;
    for (int i = 0; i < n; i++) {
      Vector3D e = gps.read(drone).subtract(drone.getPosition());
      double[] error = {e.x(), e.y(), e.z()};
      for (int k = 0; k < 3; k++) {
        sum[k] += error[k];
        sumOfSquares[k] += error[k] * error[k];
      }
      sumXy += e.x() * e.y();
      sumXz += e.x() * e.z();
      sumYz += e.y() * e.z();
    }
    for (int k = 0; k < 3; k++) {
      assertEquals(0, sum[k] / n, 0.01);
      assertEquals(0.3, Math.sqrt(sumOfSquares[k] / n), 0.01);
    }
    // Independent axes: the covariance between any two is near zero (0.09 if they were equal).
    assertEquals(0, sumXy / n, 0.005);
    assertEquals(0, sumXz / n, 0.005);
    assertEquals(0, sumYz / n, 0.005);
  }

  @Test
  public void zeroSigmaGivesExactReadings() {
    Sensor exact = new NoisySensor(Sensors.VELOCITY, 0, new Random(1));
    assertEquals(new Vector3D(4, 5, 6), exact.read(drone));
  }

  @Test
  public void rejectsInvalidArguments() {
    Random random = new Random(1);
    assertThrows(NullPointerException.class, () -> new NoisySensor(null, 1, random));
    assertThrows(NullPointerException.class, () -> new NoisySensor(Sensors.POSITION, 1, null));
    assertThrows(IllegalArgumentException.class,
        () -> new NoisySensor(Sensors.POSITION, -1, random));
    assertThrows(IllegalArgumentException.class,
        () -> new NoisySensor(Sensors.POSITION, Double.NaN, random));
  }
}
