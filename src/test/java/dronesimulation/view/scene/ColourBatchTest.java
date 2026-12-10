package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link ColourBatch}. */
public class ColourBatchTest {

  @Test
  public void collectsOneMeshPerColourInFirstUseOrder() {
    float[] box = new MeshBuilder().box(Mat4.identity(), 1, 1, 1).toArray();
    ColourBatch batch = new ColourBatch()
        .add(0x00FF00, box, Mat4.identity())
        .add(0xFF0000, box, Mat4.identity())
        .add(0x00FF00, box, Mat4.translation(5, 0, 0));
    assertEquals(List.of(0x00FF00, 0xFF0000), List.copyOf(batch.meshes().keySet()));
    assertEquals(72, batch.meshes().get(0x00FF00).vertexCount());
    assertSame(batch.builder(0xFF0000), batch.meshes().get(0xFF0000));
  }

  @Test
  public void theMeshesCannotBeChangedFromOutside() {
    ColourBatch batch = new ColourBatch();
    assertThrows(UnsupportedOperationException.class,
        () -> batch.meshes().put(1, new MeshBuilder()));
  }
}
