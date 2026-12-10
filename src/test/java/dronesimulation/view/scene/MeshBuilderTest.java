package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static dronesimulation.view.scene.Meshes.range;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests for {@link MeshBuilder}. */
public class MeshBuilderTest {

  private static final double EPS = 1e-5;

  @Test
  public void startsEmpty() {
    assertEquals(0, new MeshBuilder().vertexCount());
    assertEquals(0, new MeshBuilder().toArray().length);
  }

  @Test
  public void aBoxHasSixFacesAroundItsCentre() {
    MeshBuilder box = new MeshBuilder().box(Mat4.translation(10, 0, 0), 2, 4, 6);
    assertEquals(36, assertWellFormed(box));
    assertArrayEquals(new double[] {9, 11}, range(box, 0), EPS);
    assertArrayEquals(new double[] {-2, 2}, range(box, 1), EPS);
    assertArrayEquals(new double[] {-3, 3}, range(box, 2), EPS);
  }

  @Test
  public void aCylinderWithCapsHasTwoMoreTrianglesPerSide() {
    MeshBuilder open = new MeshBuilder().cylinder(Mat4.identity(), 1, 0, 2, 8, false);
    MeshBuilder closed = new MeshBuilder().cylinder(Mat4.identity(), 1, 0, 2, 8, true);
    assertEquals(8 * 6, assertWellFormed(open));
    assertEquals(8 * 12, assertWellFormed(closed));
    assertArrayEquals(new double[] {0, 2}, range(closed, 2), EPS);
    assertArrayEquals(new double[] {-1, 1}, range(closed, 0), EPS);
  }

  @Test
  public void aConeEndsInATipAndCanPointDown() {
    MeshBuilder up = new MeshBuilder().cone(Mat4.identity(), 1, 0, 3, 6);
    assertEquals(18, assertWellFormed(up));
    assertTrue(up.toArray()[5] > 0, "an upward cone's normals point up");
    MeshBuilder down = new MeshBuilder().cone(Mat4.identity(), 1, 3, 0, 6);
    assertWellFormed(down);
    assertTrue(down.toArray()[5] < 0, "a downward cone's normals point down");
  }

  @Test
  public void roofsFitTheUnitSquare() {
    MeshBuilder gable = new MeshBuilder().gableRoof().gableEnds();
    assertEquals(12 + 6, assertWellFormed(gable));
    assertArrayEquals(new double[] {0, 1}, range(gable, 2), EPS);
    MeshBuilder hip = new MeshBuilder().hipRoof(0.2);
    assertEquals(6 + 6 + 3 + 3, assertWellFormed(hip));
    assertArrayEquals(new double[] {-0.5, 0.5}, range(hip, 0), EPS);
    float[] data = hip.toArray();
    for (int i = 5; i < data.length; i += 6) {
      assertTrue(data[i] > 0, "every slope faces up");
    }
  }

  @Test
  public void discsAndPlanesFaceUp() {
    MeshBuilder flat = new MeshBuilder().disc(Mat4.identity(), 2, 1, 10)
        .plane(Mat4.translation(0, 0, 1), 4, 4);
    assertEquals(30 + 6, assertWellFormed(flat));
    assertArrayEquals(new double[] {1, 1}, range(flat, 2), EPS);
    float[] data = flat.toArray();
    for (int i = 5; i < data.length; i += 6) {
      assertEquals(1, data[i], EPS);
    }
  }

  @Test
  public void aHeightFieldFollowsTheHeightAndTiltsItsNormals() {
    MeshBuilder slope = new MeshBuilder().heightField((x, y) -> x, 10, 4);
    assertEquals(4 * 4 * 6, assertWellFormed(slope));
    assertArrayEquals(new double[] {-10, 10}, range(slope, 0), EPS);
    assertArrayEquals(new double[] {-10, 10}, range(slope, 2), EPS);
    float[] data = slope.toArray();
    assertEquals(-Math.sqrt(0.5), data[3], EPS);
    assertEquals(Math.sqrt(0.5), data[5], EPS);
  }

  @Test
  public void aHeightFieldNeedsTwoCells() {
    assertThrows(IllegalArgumentException.class,
        () -> new MeshBuilder().heightField((x, y) -> 0, 1, 1));
  }

  @Test
  public void aFaceNeedsFourCorners() {
    assertThrows(IllegalArgumentException.class,
        () -> new MeshBuilder().face(new double[3][3], new double[] {0, 0, 1}));
  }

  @Test
  public void appendMovesVerticesAndKeepsNormalsUnitUnderScaling() {
    float[] unit = new MeshBuilder().box(Mat4.identity(), 1, 1, 1).toArray();
    MeshBuilder big = new MeshBuilder().append(unit,
        Mat4.mul(Mat4.translation(0, 0, 5), Mat4.scale(2, 4, 8)));
    assertEquals(36, assertWellFormed(big));
    assertArrayEquals(new double[] {1, 9}, range(big, 2), EPS);
    assertArrayEquals(new double[] {-2, 2}, range(big, 1), EPS);
  }

  @Test
  public void growsPastItsFirstBuffer() {
    MeshBuilder many = new MeshBuilder();
    for (int i = 0; i < 100; i++) {
      many.box(Mat4.translation(i, 0, 0), 1, 1, 1);
    }
    assertEquals(3600, assertWellFormed(many));
  }
}
