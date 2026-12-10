package dronesimulation.view.scene;

/**
 * Paints the sky: a few bands of blue, light at the horizon and deep overhead. For the big
 * pixel look they are blended with an ordered dither pattern, as old games drew skies with few
 * colours; for the clear look they blend smoothly. The camera never rolls, so the horizon is
 * always one row of the screen.
 */
public final class PixelSky {

  /** The sky's colours from the horizon up, as 0xRRGGBB; the first is the {@link Haze}. */
  static final int[] BANDS = {Haze.COLOUR, 0xA6DAFF, 0x8FD3FF, 0x73C2F5, 0x5AAEEC};

  /** How far above the horizon the deepest blue starts, as a share of the image height. */
  static final double DEPTH = 0.9;

  /** A 4 by 4 Bayer matrix: the order in which pixels switch to the next colour. */
  private static final int[][] BAYER = {
      {0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};

  private PixelSky() {
  }

  /**
   * Paints the sky.
   *
   * @param width the image width in pixels
   * @param height the image height in pixels
   * @param horizon the row of the horizon, from the top; may lie outside the image
   * @return the pixels, row by row, as 0xAARRGGBB, fully opaque
   */
  public static int[] paint(int width, int height, double horizon) {
    if (width <= 0 || height <= 0) {
      throw new IllegalArgumentException("the sky needs a size, got " + width + " x " + height);
    }
    int[] pixels = new int[width * height];
    double span = Math.max(1, height * DEPTH);
    for (int y = 0; y < height; y++) {
      double level = (horizon - y) / span * (BANDS.length - 1);
      for (int x = 0; x < width; x++) {
        pixels[y * width + x] = 0xFF000000 | colourAt(level, x, y);
      }
    }
    return pixels;
  }

  /**
   * Paints the sky as one smooth column, for the clear look: the same bands, blended evenly
   * into each other instead of dithered. Stretched sideways it fills the view.
   *
   * @param height the column's height in pixels
   * @param horizon the row of the horizon, from the top; may lie outside the column
   * @return the pixels from the top, as 0xAARRGGBB, fully opaque
   */
  public static int[] smooth(int height, double horizon) {
    if (height <= 0) {
      throw new IllegalArgumentException("the sky needs a height, got " + height);
    }
    int[] pixels = new int[height];
    double span = Math.max(1, height * DEPTH);
    for (int y = 0; y < height; y++) {
      double level = (horizon - y) / span * (BANDS.length - 1);
      pixels[y] = 0xFF000000 | blend(level);
    }
    return pixels;
  }

  /**
   * Returns the colour at a height above the horizon, blended between the two nearest bands.
   *
   * @param level how high above the horizon, in bands: 0 at the horizon
   * @return the colour as 0xRRGGBB
   */
  static int blend(double level) {
    double clamped = Math.max(0, Math.min(BANDS.length - 1, level));
    int low = (int) Math.floor(clamped);
    int high = Math.min(BANDS.length - 1, low + 1);
    double k = clamped - low;
    int a = BANDS[low];
    int b = BANDS[high];
    int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - k) + ((b >> 16) & 0xFF) * k);
    int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - k) + ((b >> 8) & 0xFF) * k);
    int bl = (int) Math.round((a & 0xFF) * (1 - k) + (b & 0xFF) * k);
    return (r << 16) | (g << 8) | bl;
  }

  /**
   * Returns one pixel's colour.
   *
   * @param level how high above the horizon, in bands: 0 at the horizon
   * @param x the pixel's column
   * @param y the pixel's row
   * @return the colour as 0xRRGGBB
   */
  static int colourAt(double level, int x, int y) {
    double threshold = (BAYER[Math.floorMod(y, 4)][Math.floorMod(x, 4)] + 0.5) / 16;
    int band = (int) Math.floor(level + threshold - 0.5);
    return BANDS[Math.max(0, Math.min(BANDS.length - 1, band))];
  }
}
