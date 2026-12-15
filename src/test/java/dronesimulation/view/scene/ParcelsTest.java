package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for {@link Parcels}. */
public class ParcelsTest {

  /** Vertices in one box: 6 faces of 2 triangles. */
  private static final int BOX = 36;

  private static DroneSnapshot drone(double z, double payload, boolean crashed) {
    return new DroneSnapshot("d1", "Quadcopter", crashed ? "CRASHED" : "FLYING", !crashed,
        crashed, new Vector3D(3, 4, z), Vector3D.ZERO, Vector3D.ZERO, 0.6, 0.8, 0.3, 2,
        Vector3D.ZERO, null, "", 30, 5, payload);
  }

  private static WorldSnapshot world(List<DroneSnapshot> drones, List<Vector3D> parcels) {
    return new WorldSnapshot(10, 1000, false, 1, drones, List.of(), List.of(), List.of(),
        Vector3D.ZERO, parcels);
  }

  @Test
  public void nothingCarriedOrDroppedDrawsNothing() {
    assertTrue(Parcels.of(world(List.of(drone(10, 0, false)), List.of())).isEmpty());
  }

  @Test
  public void aCarriedParcelHangsUnderItsDrone() {
    Map<Integer, MeshBuilder> meshes = Parcels.of(world(List.of(drone(10, 0.5, false)),
        List.of()));
    assertEquals(BOX, meshes.get(Parcels.CARDBOARD).vertexCount());
    assertEquals(2 * BOX, meshes.get(Parcels.TAPE).vertexCount(), "a band and a lid strip");
    meshes.values().forEach(Meshes::assertWellFormed);
    double[] centre = DroneMotion.visualCentre(drone(10, 0.5, false));
    assertArrayEquals(new double[] {3, 4, centre[2] - Parcels.HANG},
        Parcels.hangPoint(drone(10, 0.5, false)), 1e-12);
  }

  @Test
  public void aParcelOnALowDroneRestsOnTheGround() {
    assertEquals(Parcels.HEIGHT, Parcels.hangPoint(drone(0, 0.5, false))[2], 1e-12);
  }

  @Test
  public void aWreckShowsNoParcel() {
    assertTrue(Parcels.of(world(List.of(drone(0, 0.5, true)), List.of())).isEmpty());
  }

  @Test
  public void everyDeliveredParcelStandsOnTheGround() {
    Map<Integer, MeshBuilder> meshes = Parcels.of(world(List.of(),
        List.of(new Vector3D(15, -25, 0), new Vector3D(-2, 1, 0))));
    assertEquals(2 * BOX, meshes.get(Parcels.CARDBOARD).vertexCount());
    assertWellFormed(meshes.get(Parcels.TAPE));
    float[] data = meshes.get(Parcels.CARDBOARD).toArray();
    float lowest = Float.MAX_VALUE;
    for (int i = 2; i < data.length; i += 6) { // x y z, then the normal
      lowest = Math.min(lowest, data[i]);
    }
    assertEquals(0, lowest, 1e-6, "it sits on the ground");
  }
}
