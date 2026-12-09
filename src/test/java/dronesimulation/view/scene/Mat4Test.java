package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Tests for {@link Mat4}: column-major 4x4 matrices acting on column vectors. */
public class Mat4Test {

  private static final double EPS = 1e-5;
  private static final double QUARTER = Math.PI / 2;

  private static void assertPoint(double[] expected, double[] actual) {
    for (int i = 0; i < expected.length; i++) {
      assertEquals(expected[i], actual[i], EPS, "component " + i);
    }
  }

  private static double[] apply(float[] m, double x, double y, double z) {
    return Mat4.transform(m, x, y, z, 1);
  }

  @Test
  public void identityLeavesPointsAlone() {
    assertPoint(new double[] {1, 2, 3, 1}, apply(Mat4.identity(), 1, 2, 3));
  }

  @Test
  public void translationMovesPointsButNotDirections() {
    float[] move = Mat4.translation(1, 2, 3);
    assertPoint(new double[] {2, 2, 3, 1}, apply(move, 1, 0, 0));
    assertPoint(new double[] {1, 0, 0, 0}, Mat4.transform(move, 1, 0, 0, 0));
  }

  @Test
  public void scaleStretchesEachAxis() {
    assertPoint(new double[] {2, 6, 12, 1}, apply(Mat4.scale(2, 3, 4), 1, 2, 3));
  }

  @Test
  public void rotationsTurnCounterClockwiseAboutTheirAxis() {
    assertPoint(new double[] {0, 0, 1, 1}, apply(Mat4.rotationX(QUARTER), 0, 1, 0));
    assertPoint(new double[] {0, 0, -1, 1}, apply(Mat4.rotationY(QUARTER), 1, 0, 0));
    assertPoint(new double[] {0, 1, 0, 1}, apply(Mat4.rotationZ(QUARTER), 1, 0, 0));
  }

  @Test
  public void anAxisAngleRotationMatchesTheAxisRotations() {
    assertArrayEquals(Mat4.rotationX(0.7), Mat4.rotation(2, 0, 0, 0.7), (float) EPS);
    assertArrayEquals(Mat4.rotationY(0.7), Mat4.rotation(0, 3, 0, 0.7), (float) EPS);
    assertArrayEquals(Mat4.rotationZ(0.7), Mat4.rotation(0, 0, 1, 0.7), (float) EPS);
    assertArrayEquals(Mat4.identity(), Mat4.rotation(0, 0, 0, 1));
    assertArrayEquals(Mat4.identity(), Mat4.rotation(1, 0, 0, 0));
  }

  @Test
  public void mulAppliesTheRightHandMatrixFirst() {
    float[] m = Mat4.mul(Mat4.translation(10, 0, 0), Mat4.scale(2, 2, 2));
    assertPoint(new double[] {12, 0, 0, 1}, apply(m, 1, 0, 0));
    float[] chain = Mat4.mul(Mat4.translation(10, 0, 0), Mat4.rotationZ(QUARTER),
        Mat4.scale(2, 2, 2));
    assertPoint(new double[] {10, 2, 0, 1}, apply(chain, 1, 0, 0));
  }

  @Test
  public void alignZTurnsTheZAxisOntoADirection() {
    assertPoint(new double[] {1, 0, 0, 0}, Mat4.transform(Mat4.alignZ(5, 0, 0), 0, 0, 1, 0));
    double s = Math.sqrt(1.0 / 3);
    assertPoint(new double[] {s, s, s, 0}, Mat4.transform(Mat4.alignZ(1, 1, 1), 0, 0, 1, 0));
    assertPoint(new double[] {0, 0, -1, 0}, Mat4.transform(Mat4.alignZ(0, 0, -2), 0, 0, 1, 0));
    assertArrayEquals(Mat4.identity(), Mat4.alignZ(0, 0, 3), (float) EPS);
    assertArrayEquals(Mat4.identity(), Mat4.alignZ(0, 0, 0));
  }

  @Test
  public void lookAtPutsTheEyeAtTheOriginLookingDownMinusZ() {
    float[] view = Mat4.lookAt(new double[] {0, -10, 0}, new double[] {0, 0, 0},
        new double[] {0, 0, 1});
    assertPoint(new double[] {0, 0, 0, 1}, apply(view, 0, -10, 0));
    assertPoint(new double[] {0, 0, -10, 1}, apply(view, 0, 0, 0));
    assertPoint(new double[] {0, 1, -10, 1}, apply(view, 0, 0, 1));
    assertPoint(new double[] {1, 0, -10, 1}, apply(view, 1, 0, 0));
  }

  @Test
  public void perspectiveMapsTheNearAndFarPlanesToMinusOneAndOne() {
    float[] p = Mat4.perspective(QUARTER, 2, 1, 100);
    double[] near = Mat4.transform(p, 0, 0, -1, 1);
    double[] far = Mat4.transform(p, 0, 0, -100, 1);
    assertEquals(-1, near[2] / near[3], EPS);
    assertEquals(1, far[2] / far[3], EPS);
    double[] corner = Mat4.transform(p, 2, 1, -1, 1);
    assertEquals(1, corner[0] / corner[3], EPS);
    assertEquals(1, corner[1] / corner[3], EPS);
  }

  @Test
  public void invertUndoesAMatrix() {
    float[] m = Mat4.mul(Mat4.translation(1, -2, 3), Mat4.rotation(1, 2, 3, 0.9),
        Mat4.scale(2, 3, 0.5));
    assertArrayEquals(Mat4.identity(), Mat4.mul(m, Mat4.invert(m)), 1e-4f);
    assertArrayEquals(Mat4.identity(), Mat4.mul(Mat4.invert(m), m), 1e-4f);
  }

  @Test
  public void invertRefusesASingularMatrix() {
    assertThrows(ArithmeticException.class, () -> Mat4.invert(Mat4.scale(1, 0, 1)));
  }
}
