package dronesimulation.view.scene;

import java.util.List;

/**
 * Draws a drone's trail, as a smooth ribbon that tapers off behind it like a contrail, and its
 * target, as an open block frame over a dotted column.
 */
public final class VoxelMarks {

  /** The trail's width at its oldest end, as a share of its width at the drone. */
  public static final double OLDEST_SHARE = 0.15;
  /** Gap between the cubes of the column under a target, in m. */
  public static final double COLUMN_GAP = 2.0;
  /** The target cube's smallest side, in m. */
  public static final double MIN_TARGET_SIZE = 1.0;
  /** The target cube's side, as a multiple of the line width. */
  public static final double TARGET_PER_WIDTH = 6.0;
  /** The thickness of the target frame's edges, as a multiple of the line width. */
  public static final double EDGE_PER_WIDTH = 1.2;
  /** The column cubes' side, as a multiple of the line width. */
  public static final double COLUMN_PER_WIDTH = 1.5;
  /** The side of the square plate on the ground under a target, in m. */
  public static final double PLATE_SIZE = 1.6;
  /** The plate's thickness, in m. */
  public static final double PLATE_THICKNESS = 0.1;

  private VoxelMarks() {
    // static helpers only
  }

  /**
   * Adds a trail as one unbroken ribbon through its points, widest at the newest point and
   * narrowing towards the oldest, so it fades out behind the drone.
   *
   * @param out where the ribbon goes
   * @param trail the trail points, oldest first, each {x, y, z}
   * @param width the ribbon's width at the drone, in m
   */
  public static void trail(MeshBuilder out, List<double[]> trail, double width) {
    int n = trail.size();
    for (int i = 1; i < n; i++) {
      double share = (double) i / (n - 1); // 1 at the drone, near 0 at the oldest point
      double w = width * (OLDEST_SHARE + (1 - OLDEST_SHARE) * share);
      Lines.segment(out, trail.get(i - 1), trail.get(i), w);
    }
  }

  /**
   * Adds a target beacon: the open frame of a cube around the target, so a drone that has
   * arrived can still be seen inside it, a dotted column of small cubes down to the ground, and
   * a flat plate on the ground under it.
   *
   * @param out where the cubes go
   * @param x the target's x
   * @param y the target's y
   * @param z the target's height
   * @param width the line width in m, which sets the size of the cubes
   */
  public static void beacon(MeshBuilder out, double x, double y, double z, double width) {
    double side = Math.max(MIN_TARGET_SIZE, width * TARGET_PER_WIDTH);
    frame(out, x, y, z, side, width * EDGE_PER_WIDTH);
    double dot = width * COLUMN_PER_WIDTH;
    // stop a gap short of the cube, so the column does not run into it
    for (double h = COLUMN_GAP / 2; h < z - side / 2 - COLUMN_GAP / 2; h += COLUMN_GAP) {
      out.box(Mat4.translation(x, y, h), dot, dot, dot);
    }
    out.box(Mat4.translation(x, y, PLATE_THICKNESS / 2), PLATE_SIZE, PLATE_SIZE,
        PLATE_THICKNESS);
  }

  /**
   * Adds the twelve edges of a cube as thin bars, inside the cube's outline.
   *
   * @param out where the bars go
   * @param x the centre's x
   * @param y the centre's y
   * @param z the centre's height
   * @param side the cube's side
   * @param edge the bars' thickness
   */
  static void frame(MeshBuilder out, double x, double y, double z, double side, double edge) {
    double t = Math.min(edge, side / 2);
    double off = side / 2 - t / 2;
    for (int i = -1; i <= 1; i += 2) {
      for (int j = -1; j <= 1; j += 2) {
        out.box(Mat4.translation(x, y + i * off, z + j * off), side, t, t); // along x
        out.box(Mat4.translation(x + i * off, y, z + j * off), t, side, t); // along y
        out.box(Mat4.translation(x + i * off, y + j * off, z), t, t, side); // along z
      }
    }
  }
}
