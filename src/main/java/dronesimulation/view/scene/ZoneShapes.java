package dronesimulation.view.scene;

/**
 * The shapes of a no-fly zone in the 3D view: an upright column the drones must stay out of,
 * with see-through walls and a lid, and bright bands round it at the ground, every
 * {@link #BAND_GAP} metres and at its ceiling, so its size and height read at a glance.
 */
public final class ZoneShapes {

  /** How many flat sides the column has. */
  public static final int SEGMENTS = 24;
  /** The height between two bands, in m. */
  public static final double BAND_GAP = 10;
  /** The height of the lowest band, just above the ground so it is not hidden in it, in m. */
  public static final double GROUND_BAND = 0.2;

  private ZoneShapes() {
  }

  /**
   * Adds the column's walls and its lid.
   *
   * @param out where they go
   * @param cx the centre's x
   * @param cy the centre's y
   * @param radius the radius, in m
   * @param ceiling the height of the top, in m
   */
  public static void walls(MeshBuilder out, double cx, double cy, double radius,
      double ceiling) {
    for (int i = 0; i < SEGMENTS; i++) {
      double a0 = 2 * Math.PI * i / SEGMENTS;
      double a1 = 2 * Math.PI * (i + 1) / SEGMENTS;
      double mid = (a0 + a1) / 2;
      double x0 = cx + radius * Math.cos(a0);
      double y0 = cy + radius * Math.sin(a0);
      double x1 = cx + radius * Math.cos(a1);
      double y1 = cy + radius * Math.sin(a1);
      out.face(new double[][] {{x0, y0, 0}, {x1, y1, 0}, {x1, y1, ceiling}, {x0, y0, ceiling}},
          new double[] {Math.cos(mid), Math.sin(mid), 0});
    }
    out.disc(Mat4.translation(cx, cy, 0), radius, ceiling, SEGMENTS);
  }

  /**
   * Adds the bands round the column: one just above the ground, one every {@link #BAND_GAP}
   * metres up, and one at the ceiling.
   *
   * @param out where they go
   * @param cx the centre's x
   * @param cy the centre's y
   * @param radius the radius, in m
   * @param ceiling the height of the top, in m
   * @param width the bands' width, in m
   */
  public static void bands(MeshBuilder out, double cx, double cy, double radius, double ceiling,
      double width) {
    Lines.ring(out, cx, cy, Math.min(GROUND_BAND, ceiling), radius, SEGMENTS, width);
    for (double z = BAND_GAP; z < ceiling - BAND_GAP / 2; z += BAND_GAP) {
      Lines.ring(out, cx, cy, z, radius, SEGMENTS, width);
    }
    Lines.ring(out, cx, cy, ceiling, radius, SEGMENTS, width);
  }
}
