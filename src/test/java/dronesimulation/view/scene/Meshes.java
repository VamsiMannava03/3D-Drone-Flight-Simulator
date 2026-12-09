package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks shared by the mesh tests. */
final class Meshes {

  private Meshes() {
  }

  /**
   * Checks that a mesh is whole triangles of finite points with unit normals.
   *
   * @param mesh the mesh
   * @return its vertex count
   */
  static int assertWellFormed(MeshBuilder mesh) {
    float[] data = mesh.toArray();
    assertEquals(0, data.length % 6, "six floats a vertex");
    assertEquals(mesh.vertexCount(), data.length / 6);
    assertEquals(0, mesh.vertexCount() % 3, "whole triangles");
    for (int i = 0; i < data.length; i += 6) {
      for (int k = 0; k < 6; k++) {
        assertTrue(Float.isFinite(data[i + k]), "vertex " + i / 6 + " is finite");
      }
      double len = Math.sqrt(data[i + 3] * data[i + 3] + data[i + 4] * data[i + 4]
          + data[i + 5] * data[i + 5]);
      assertEquals(1, len, 1e-4, "normal of vertex " + i / 6);
    }
    return mesh.vertexCount();
  }

  /**
   * Returns the lowest and highest value of one coordinate.
   *
   * @param mesh the mesh
   * @param axis 0 for x, 1 for y, 2 for z
   * @return {min, max}
   */
  static double[] range(MeshBuilder mesh, int axis) {
    float[] data = mesh.toArray();
    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    for (int i = axis; i < data.length; i += 6) {
      min = Math.min(min, data[i]);
      max = Math.max(max, data[i]);
    }
    return new double[] {min, max};
  }
}
