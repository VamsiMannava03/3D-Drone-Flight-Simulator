package dronesimulation.view.scene;

/**
 * Distance haze for the pixel look: land far from the town fades towards the sky's colour at
 * the horizon, in a few hard steps rather than smoothly, as fog does in a block game. Steps
 * also keep the number of colours, and so of meshes, small.
 */
public final class Haze {

  /** The colour far land fades towards, the sky just above the horizon, as 0xRRGGBB. */
  public static final int COLOUR = 0xBFE3FA;

  /** Where each step starts, as a distance from the town's centre in m. */
  private static final double[] STARTS = {0, 650, 1050, 1550, 2200};
  /** How much of the haze colour each step mixes in. */
  private static final double[] AMOUNTS = {0, 0.12, 0.25, 0.38, 0.52};

  private Haze() {
  }

  /**
   * Returns the haze step of a place.
   *
   * @param x the x, in m
   * @param y the y, in m
   * @return 0 near the town, up to {@link #steps()} - 1 at the edge of the world
   */
  public static int step(double x, double y) {
    double r = Math.hypot(x, y);
    int step = 0;
    while (step + 1 < STARTS.length && r >= STARTS[step + 1]) {
      step++;
    }
    return step;
  }

  /**
   * Returns how many haze steps there are.
   *
   * @return the number of steps
   */
  public static int steps() {
    return STARTS.length;
  }

  /**
   * Mixes a colour with the haze colour, by a step's amount.
   *
   * @param rgb the colour as 0xRRGGBB
   * @param step the haze step, from {@link #step}
   * @return the hazed colour
   */
  public static int apply(int rgb, int step) {
    double k = AMOUNTS[Math.max(0, Math.min(AMOUNTS.length - 1, step))];
    return mix((rgb >> 16) & 0xFF, (COLOUR >> 16) & 0xFF, k) << 16
        | mix((rgb >> 8) & 0xFF, (COLOUR >> 8) & 0xFF, k) << 8
        | mix(rgb & 0xFF, COLOUR & 0xFF, k);
  }

  /**
   * Hazes a colour for a place.
   *
   * @param rgb the colour as 0xRRGGBB
   * @param x the x, in m
   * @param y the y, in m
   * @return the colour as seen from the town
   */
  public static int at(int rgb, double x, double y) {
    return apply(rgb, step(x, y));
  }

  private static int mix(int a, int b, double k) {
    return (int) Math.round(a + (b - a) * k);
  }
}
