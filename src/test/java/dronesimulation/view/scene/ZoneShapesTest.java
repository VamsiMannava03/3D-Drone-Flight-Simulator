package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static dronesimulation.view.scene.Meshes.range;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Tests for {@link ZoneShapes}. */
public class ZoneShapesTest {

  private static final double EPS = 1e-4;

  @Test
  public void theWallsAndLidFillTheZone() {
    MeshBuilder out = new MeshBuilder();
    ZoneShapes.walls(out, 20, 10, 5, 30);

    // a quad (6 vertices) a side, and a triangle (3) a side for the lid
    assertEquals(ZoneShapes.SEGMENTS * 9, assertWellFormed(out));
    assertArrayEquals(new double[] {15, 25}, range(out, 0), EPS);
    assertArrayEquals(new double[] {0, 30}, range(out, 2), EPS);
  }

  @Test
  public void bandsGoAtTheGroundEveryTenMetresAndTheCeiling() {
    MeshBuilder ring = new MeshBuilder();
    Lines.ring(ring, 0, 0, 0, 5, ZoneShapes.SEGMENTS, 0.3);
    int perRing = ring.vertexCount();

    MeshBuilder out = new MeshBuilder();
    ZoneShapes.bands(out, 0, 0, 5, 30, 0.3);

    // 0.2, 10, 20 and 30 m
    assertEquals(4 * perRing, assertWellFormed(out));
    assertArrayEquals(new double[] {0.2 - 0.15, 30 + 0.15}, range(out, 2), EPS);
  }

  @Test
  public void aLowZoneHasJustTheGroundAndCeilingBands() {
    MeshBuilder ring = new MeshBuilder();
    Lines.ring(ring, 0, 0, 0, 5, ZoneShapes.SEGMENTS, 0.3);

    MeshBuilder out = new MeshBuilder();
    ZoneShapes.bands(out, 0, 0, 5, 12, 0.3);

    assertEquals(2 * ring.vertexCount(), out.vertexCount());
  }
}
