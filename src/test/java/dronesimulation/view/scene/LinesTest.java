package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static dronesimulation.view.scene.Meshes.range;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link Lines}. */
public class LinesTest {

  private static final double EPS = 1e-5;

  @Test
  public void aSegmentIsTwoCrossedStrips() {
    MeshBuilder out = new MeshBuilder();
    Lines.segment(out, new double[] {0, 0, 0}, new double[] {10, 0, 0}, 0.2);
    assertEquals(12, assertWellFormed(out));
    assertArrayEquals(new double[] {0, 10}, range(out, 0), EPS);
    assertArrayEquals(new double[] {-0.1, 0.1}, range(out, 1), EPS);
    assertArrayEquals(new double[] {-0.1, 0.1}, range(out, 2), EPS);
  }

  @Test
  public void aVerticalSegmentStillHasWidth() {
    MeshBuilder out = new MeshBuilder();
    Lines.segment(out, new double[] {0, 0, 0}, new double[] {0, 0, 5}, 0.2);
    assertEquals(12, assertWellFormed(out));
    assertArrayEquals(new double[] {-0.1, 0.1}, range(out, 0), EPS);
  }

  @Test
  public void aZeroLengthSegmentAddsNothing() {
    MeshBuilder out = new MeshBuilder();
    Lines.segment(out, new double[] {1, 1, 1}, new double[] {1, 1, 1}, 0.2);
    assertEquals(0, out.vertexCount());
  }

  @Test
  public void aPolylineJoinsItsPoints() {
    MeshBuilder out = new MeshBuilder();
    Lines.polyline(out, List.of(new double[] {0, 0, 0}, new double[] {1, 0, 0},
        new double[] {1, 1, 0}), 0.1);
    assertEquals(24, assertWellFormed(out));
  }

  @Test
  public void aRingCirclesItsCentreAtOneHeight() {
    MeshBuilder out = new MeshBuilder();
    Lines.ring(out, 5, 5, 2, 3, 12, 0.1);
    assertEquals(12 * 12, assertWellFormed(out));
    assertArrayEquals(new double[] {2 - 0.05, 2 + 0.05}, range(out, 2), EPS);
    assertArrayEquals(new double[] {2 - 0.05, 8 + 0.05}, range(out, 0), 1e-2);
  }
}
