package dronesimulation.view.scene;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Draws parcels as taped cardboard boxes: one hanging on a line under every drone that carries
 * a payload, and one on the ground wherever a payload was dropped.
 */
public final class Parcels {

  /** The cardboard's colour. */
  public static final int CARDBOARD = 0xC68B4E;

  /** The colour of the tape round the box. */
  public static final int TAPE = 0xF1DDA0;

  /** How wide and deep a parcel is drawn, in m: larger than life, like the drones. */
  public static final double SIZE = 1.1;

  /** How tall a parcel is drawn, in m. */
  public static final double HEIGHT = 0.8;

  /** How far below the drone's centre the top of a carried parcel hangs, in m. */
  public static final double HANG = 1.0;

  /** How wide the tape is, in m. */
  static final double TAPE_WIDTH = 0.2;

  private Parcels() {
  }

  /**
   * Builds every parcel of a moment.
   *
   * @param s the snapshot
   * @return the meshes by colour: cardboard and tape
   */
  public static Map<Integer, MeshBuilder> of(WorldSnapshot s) {
    Map<Integer, MeshBuilder> meshes = new LinkedHashMap<>();
    for (DroneSnapshot d : s.drones()) {
      if (d.payload() > 0 && !d.crashed()) {
        double[] top = hangPoint(d);
        box(meshes, top[0], top[1], top[2] - HEIGHT / 2);
      }
    }
    for (Vector3D spot : s.parcels()) {
      box(meshes, spot.x(), spot.y(), spot.z() + HEIGHT / 2);
    }
    return meshes;
  }

  /**
   * Returns where the top of a carried parcel hangs: below the drone, but never under the
   * ground, so a drone just loaded lifts the parcel off the ground as it climbs.
   *
   * @param d the drone
   * @return the point {x, y, z}
   */
  public static double[] hangPoint(DroneSnapshot d) {
    double[] centre = DroneMotion.visualCentre(d);
    return new double[] {centre[0], centre[1], Math.max(HEIGHT, centre[2] - HANG)};
  }

  private static void box(Map<Integer, MeshBuilder> meshes, double x, double y, double z) {
    float[] at = Mat4.translation(x, y, z);
    meshes.computeIfAbsent(CARDBOARD, c -> new MeshBuilder()).box(at, SIZE, SIZE, HEIGHT);
    MeshBuilder tape = meshes.computeIfAbsent(TAPE, c -> new MeshBuilder());
    // a band round the box, and a strip over the lid where the flaps meet
    double over = 0.02;
    tape.box(at, TAPE_WIDTH, SIZE + over, HEIGHT + over);
    tape.box(Mat4.translation(x, y, z + HEIGHT / 2), SIZE + over, TAPE_WIDTH, over * 2);
  }
}
