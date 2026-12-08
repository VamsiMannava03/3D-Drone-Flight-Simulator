package dronesimulation.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Vector3D}.
 */
public class Vector3DTest {

  private static final double EPS = 1e-9;

  private static void assertVector(double x, double y, double z, Vector3D actual) {
    assertEquals(x, actual.x(), EPS);
    assertEquals(y, actual.y(), EPS);
    assertEquals(z, actual.z(), EPS);
  }

  @Test
  public void storesComponents() {
    assertVector(1, 2, 3, new Vector3D(1, 2, 3));
  }

  @Test
  public void zeroIsAllZeros() {
    assertVector(0, 0, 0, Vector3D.ZERO);
  }

  @Test
  public void upIsUnitZ() {
    assertVector(0, 0, 1, Vector3D.UP);
  }

  @Test
  public void rejectsNaNAndInfinity() {
    assertThrows(IllegalArgumentException.class, () -> new Vector3D(Double.NaN, 0, 0));
    assertThrows(IllegalArgumentException.class, () -> new Vector3D(0, Double.POSITIVE_INFINITY, 0));
    assertThrows(IllegalArgumentException.class, () -> new Vector3D(0, 0, Double.NEGATIVE_INFINITY));
  }

  @Test
  public void addAndSubtract() {
    Vector3D a = new Vector3D(1, 2, 3);
    Vector3D b = new Vector3D(4, -5, 6);
    assertVector(5, -3, 9, a.add(b));
    assertVector(-3, 7, -3, a.subtract(b));
  }

  @Test
  public void scaleMultipliesEveryComponent() {
    assertVector(2, -4, 6, new Vector3D(1, -2, 3).scale(2));
    assertVector(0, 0, 0, new Vector3D(1, -2, 3).scale(0));
  }

  @Test
  public void operationsDoNotModifyTheOriginal() {
    Vector3D a = new Vector3D(1, 2, 3);
    a.add(new Vector3D(1, 1, 1));
    a.scale(10);
    a.normalize();
    assertVector(1, 2, 3, a);
  }

  @Test
  public void dotProduct() {
    assertEquals(32, new Vector3D(1, 2, 3).dot(new Vector3D(4, 5, 6)), EPS);
    assertEquals(0, new Vector3D(1, 0, 0).dot(new Vector3D(0, 1, 0)), EPS);
  }

  @Test
  public void crossProduct() {
    assertVector(-3, 6, -3, new Vector3D(1, 2, 3).cross(new Vector3D(4, 5, 6)));
    Vector3D x = new Vector3D(1, 0, 0);
    Vector3D y = new Vector3D(0, 1, 0);
    assertVector(0, 0, 1, x.cross(y));
    assertVector(0, 0, -1, y.cross(x));
  }

  @Test
  public void crossProductIsPerpendicularToBothInputs() {
    Vector3D a = new Vector3D(1, 2, 3);
    Vector3D b = new Vector3D(4, 5, 6);
    Vector3D c = a.cross(b);
    assertEquals(0, c.dot(a), EPS);
    assertEquals(0, c.dot(b), EPS);
  }

  @Test
  public void crossProductOfParallelVectorsIsZero() {
    Vector3D a = new Vector3D(1, 2, 3);
    assertVector(0, 0, 0, a.cross(a.scale(3)));
  }

  @Test
  public void magnitude() {
    assertEquals(5, new Vector3D(3, 4, 0).magnitude(), EPS);
    assertEquals(3, new Vector3D(1, 2, 2).magnitude(), EPS);
    assertEquals(0, Vector3D.ZERO.magnitude(), EPS);
  }

  @Test
  public void normalizeGivesUnitLengthAndKeepsDirection() {
    Vector3D n = new Vector3D(0, 3, 4).normalize();
    assertVector(0, 0.6, 0.8, n);
    assertEquals(1, n.magnitude(), EPS);
  }

  @Test
  public void handlesExtremeMagnitudes() {
    assertEquals(1e308, new Vector3D(1e308, 0, 0).magnitude(), 1e293);
    assertEquals(5e-320, new Vector3D(3e-320, 4e-320, 0).magnitude(), 1e-322);
    Vector3D huge = new Vector3D(1e308, 1e308, 0).normalize();
    assertEquals(Math.sqrt(0.5), huge.x(), EPS);
    assertEquals(Math.sqrt(0.5), huge.y(), EPS);
    assertEquals(1, new Vector3D(0, 0, 1e-320).normalize().z(), EPS);
  }

  @Test
  public void normalizeOfZeroVectorThrows() {
    assertThrows(IllegalStateException.class, Vector3D.ZERO::normalize);
    assertThrows(IllegalStateException.class, new Vector3D(-0.0, 0, -0.0)::normalize);
  }

  @Test
  public void magnitudeOfAHugeVectorDoesNotOverflow() {
    // The squares overflow to infinity although the length itself fits in a double
    assertEquals(1e308, new Vector3D(1e308, 0, 0).magnitude(), 0);
    assertEquals(1, new Vector3D(3e200, 4e200, 0).magnitude() / 5e200, EPS);
  }

  @Test
  public void magnitudeOfATinyVectorDoesNotUnderflow() {
    // The squares underflow to zero although the vector is not the zero vector
    assertEquals(1e-200, new Vector3D(0, -1e-200, 0).magnitude(), 0);
    assertEquals(1, new Vector3D(3e-200, 0, 4e-200).magnitude() / 5e-200, EPS);
    assertEquals(Double.MIN_VALUE, new Vector3D(0, 0, Double.MIN_VALUE).magnitude(), 0);
  }

  @Test
  public void magnitudeIsInfiniteOnlyWhenTheLengthIsTooLargeForADouble() {
    double max = Double.MAX_VALUE;
    assertEquals(Double.POSITIVE_INFINITY, new Vector3D(max, max, 0).magnitude(), 0);
  }

  @Test
  public void normalizeWorksForHugeAndTinyVectors() {
    assertVector(1, 0, 0, new Vector3D(1e308, 0, 0).normalize());
    assertVector(Math.sqrt(0.5), Math.sqrt(0.5), 0, new Vector3D(1e200, 1e200, 0).normalize());
    double max = Double.MAX_VALUE;
    assertVector(Math.sqrt(0.5), 0, -Math.sqrt(0.5), new Vector3D(max, 0, -max).normalize());
    assertVector(0, 0, -1, new Vector3D(0, 0, -1e-200).normalize());
    assertVector(1, 0, 0, new Vector3D(Double.MIN_VALUE, 0, 0).normalize());
    // Squares in the subnormal range lose digits, so this used to give (0.6036, 0.8048, 0)
    assertVector(0.6, 0.8, 0, new Vector3D(3e-162, 4e-162, 0).normalize());
  }

  @Test
  public void normalizeGivesAUnitVectorForVectorsOfAnySize() {
    Random random = new Random(42);
    for (int i = 0; i < 1000; i++) {
      // Sizes from 1e-300 to 1e300, far past where the squares overflow or underflow
      double size = Math.pow(10, random.nextInt(601) - 300);
      Vector3D v = new Vector3D(random.nextGaussian() * size, random.nextGaussian() * size,
          random.nextGaussian() * size);
      Vector3D n = v.normalize();
      assertEquals(1, n.magnitude(), 1e-15, v::toString);
      assertEquals(Math.signum(v.x()), Math.signum(n.x()), 0, v::toString);
      assertEquals(Math.signum(v.y()), Math.signum(n.y()), 0, v::toString);
      assertEquals(Math.signum(v.z()), Math.signum(n.z()), 0, v::toString);
    }
  }

  @Test
  public void equalityIsByValue() {
    assertEquals(new Vector3D(1, 2, 3), new Vector3D(1, 2, 3));
    assertEquals(new Vector3D(1, 2, 3).hashCode(), new Vector3D(1, 2, 3).hashCode());
    assertNotEquals(new Vector3D(1, 2, 3), new Vector3D(1, 2, 4));
  }

  @Test
  public void supportsSemiImplicitEulerFreeFall() {
    Vector3D gravity = new Vector3D(0, 0, -9.81);
    double dt = 0.01;
    Vector3D velocity = Vector3D.ZERO;
    Vector3D position = Vector3D.ZERO;
    for (int i = 0; i < 100; i++) {
      velocity = velocity.add(gravity.scale(dt));
      position = position.add(velocity.scale(dt));
    }
    assertVector(0, 0, -9.81, velocity);
    assertVector(0, 0, -4.95405, position);
  }
}
