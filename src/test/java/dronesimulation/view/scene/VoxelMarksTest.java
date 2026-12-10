package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static dronesimulation.view.scene.Meshes.range;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link VoxelMarks}. */
public class VoxelMarksTest {

  private static final double EPS = 1e-5;
  private static final int CUBE = new MeshBuilder().box(Mat4.identity(), 1, 1, 1).vertexCount();

  private static List<double[]> straightTrail(int points) {
    List<double[]> trail = new ArrayList<>();
    for (int i = 0; i < points; i++) {
      trail.add(new double[] {i, 0, 10});
    }
    return trail;
  }

  @Test
  public void aTrailIsOneRibbonThroughAllItsPoints() {
    MeshBuilder out = new MeshBuilder();
    VoxelMarks.trail(out, straightTrail(9), 0.5);
    // a segment is two crossed strips of 6 vertices each
    assertEquals(8 * 12, assertWellFormed(out));
    assertArrayEquals(new double[] {0, 8}, range(out, 0), EPS);
  }

  @Test
  public void theRibbonIsWidestAtTheDroneAndNarrowBehindIt() {
    List<double[]> trail = straightTrail(11);
    MeshBuilder newest = new MeshBuilder();
    VoxelMarks.trail(newest, trail.subList(0, 11), 1.0);
    // the last segment, from x = 9 to 10, is the full 1 m wide
    assertArrayEquals(new double[] {-0.5, 0.5}, range(newest, 1), EPS);

    MeshBuilder oldest = new MeshBuilder();
    Lines.segment(oldest, trail.get(0), trail.get(1), 1.0 * (VoxelMarks.OLDEST_SHARE
        + (1 - VoxelMarks.OLDEST_SHARE) * 0.1));
    MeshBuilder first = new MeshBuilder();
    VoxelMarks.trail(first, trail.subList(0, 11), 1.0);
    float[] all = first.toArray();
    float[] start = Arrays.copyOf(all, oldest.toArray().length);
    assertArrayEquals(oldest.toArray(), start, (float) EPS, "the first segment is narrow");
  }

  @Test
  public void aTrailOfOnePointAddsNothing() {
    MeshBuilder out = new MeshBuilder();
    VoxelMarks.trail(out, straightTrail(1), 0.5);
    assertEquals(0, out.vertexCount());
  }

  @Test
  public void aFrameIsTwelveEdgesAroundAnEmptyMiddle() {
    MeshBuilder out = new MeshBuilder();
    VoxelMarks.frame(out, 0, 0, 0, 2, 0.2);

    assertEquals(12 * CUBE, assertWellFormed(out));
    assertArrayEquals(new double[] {-1, 1}, range(out, 0), EPS);
    assertArrayEquals(new double[] {-1, 1}, range(out, 2), EPS);
    float[] data = out.toArray();
    for (int i = 0; i < data.length; i += 6) {
      // each bar runs along one axis and sits at the edge in the other two, 0.8 to 1 m out,
      // so every corner is at the edge in at least two axes and the middle stays open
      int atEdge = 0;
      for (int k = 0; k < 3; k++) {
        if (Math.abs(data[i + k]) >= 0.8 - EPS) {
          atEdge++;
        }
      }
      assertTrue(atEdge >= 2, "vertex " + i / 6 + " is at an edge");
    }
  }

  @Test
  public void anEmptyTrailAddsNothing() {
    MeshBuilder out = new MeshBuilder();
    VoxelMarks.trail(out, List.of(), 0.5);
    assertEquals(0, out.vertexCount());
  }

  @Test
  public void aBeaconIsACubeFrameAColumnAndAPlate() {
    MeshBuilder out = new MeshBuilder();
    VoxelMarks.beacon(out, 3, 4, 10, 0.1);
    // dots at 1, 3, 5 and 7 stop a gap short of the 1 m frame at 9.5..10.5
    assertEquals((12 + 4 + 1) * CUBE, assertWellFormed(out));
    assertArrayEquals(new double[] {0, 10.5}, range(out, 2), EPS);
    assertArrayEquals(new double[] {3 - 0.8, 3 + 0.8}, range(out, 0), EPS);
  }

  @Test
  public void aBeaconGrowsWithTheLineWidth() {
    MeshBuilder out = new MeshBuilder();
    VoxelMarks.beacon(out, 0, 0, 0.5, 0.5);
    // a 3 m frame and no column, since the target is close to the ground
    assertEquals((12 + 1) * CUBE, assertWellFormed(out));
    assertArrayEquals(new double[] {-1.5, 1.5}, range(out, 1), EPS);
  }
}
