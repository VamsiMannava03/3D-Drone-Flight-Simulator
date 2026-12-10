package dronesimulation.view.scene;

/**
 * The ground as blocks, for the 3D view's pixel look: square columns of land whose tops step up
 * in whole blocks, with the river's water filling the low ones.
 *
 * <p>Blocks are small near the town and grow with distance, so the whole landscape stays cheap
 * to draw: {@link #INNER_CELL} m blocks out to {@link #INNER_HALF} m from the centre,
 * {@link #MIDDLE_CELL} m blocks out to {@link #MIDDLE_HALF} m, and {@link #OUTER_CELL} m blocks
 * out to {@link TownBuilder#TERRAIN_HALF_SIZE} m. Heights are rounded to a whole number of
 * steps, which grow the same way, so the hills come out as terraces.
 *
 * <p>Everything is worked out from {@link Landscape#heightAt}, so the same land is built every
 * time.
 */
final class VoxelTerrain {

  /** Block size near the town, in m. */
  static final double INNER_CELL = 8;
  /** Half the side of the square of small blocks, in m. */
  static final double INNER_HALF = 480;
  /** Block size in the hills, in m. */
  static final double MIDDLE_CELL = 24;
  /** Half the side of the square of middle blocks, in m. */
  static final double MIDDLE_HALF = 1440;
  /** Block size at the edge of the world, in m. */
  static final double OUTER_CELL = 120;

  /** Height step of the small, middle and outer blocks, in m. */
  static final double[] STEPS = {1, 4, 15};

  /** How far the sides of the blocks at the edge of the world reach down, in m. */
  static final double WORLD_FLOOR = -40;

  /** The top of a river block in the hills and at the edge, just under the water, in m. */
  static final double RIVER_BED = -1;

  /** Brightness changes that give neighbouring blocks slightly different shades. */
  private static final double[] SHADES = {1.0, 0.94, 1.06};

  private static final double[] UP = {0, 0, 1};
  private static final double[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

  private VoxelTerrain() {
  }

  /**
   * Tells which ring of blocks a point is in.
   *
   * @param x the x, in m
   * @param y the y, in m
   * @return 0 near the town, 1 in the hills, 2 at the edge
   */
  static int zone(double x, double y) {
    double r = Math.max(Math.abs(x), Math.abs(y));
    if (r < INNER_HALF) {
      return 0;
    }
    return r < MIDDLE_HALF ? 1 : 2;
  }

  /**
   * Returns the size of the blocks in a ring.
   *
   * @param zone the ring, from {@link #zone}
   * @return the side of a block, in m
   */
  static double cellSize(int zone) {
    return zone == 0 ? INNER_CELL : zone == 1 ? MIDDLE_CELL : OUTER_CELL;
  }

  /**
   * Returns the top of the block that a point stands on: the land's height at the block's
   * centre, rounded to the block's height step. Away from the town the blocks are wider than
   * the river, so any block its centre line runs through is a river block, at
   * {@link #RIVER_BED}, and the river runs unbroken to the edge of the world.
   *
   * @param x the x, in m
   * @param y the y, in m
   * @return the height of the block's top, in m
   */
  static double blockTop(double x, double y) {
    int zone = zone(x, y);
    double cell = cellSize(zone);
    double cx = (Math.floor(x / cell) + 0.5) * cell;
    double cy = (Math.floor(y / cell) + 0.5) * cell;
    double step = STEPS[zone];
    if (zone > 0 && riverCrosses(cx, cy, cell)) {
      return RIVER_BED;
    }
    return Math.round(Landscape.heightAt(cx, cy) / step) * step;
  }

  /**
   * Tells whether the river's centre line runs through a block, checked along its length.
   *
   * @param cx the block's centre x, in m
   * @param cy the block's centre y, in m
   * @param cell the block's side, in m
   * @return {@code true} if the line passes through it
   */
  static boolean riverCrosses(double cx, double cy, double cell) {
    for (int i = 0; i <= 8; i++) {
      double y = cy - cell / 2 + cell * i / 8;
      if (Math.abs(Landscape.riverCentreX(y) - cx) <= cell / 2) {
        return true;
      }
    }
    return false;
  }

  /**
   * Tells whether the block a point stands on is under the river's water.
   *
   * @param x the x, in m
   * @param y the y, in m
   * @return {@code true} if the block's top is below {@link Landscape#WATER_LEVEL}
   */
  static boolean underWater(double x, double y) {
    return blockTop(x, y) < Landscape.WATER_LEVEL;
  }

  /**
   * Builds the blocks: for every block its top, coloured by place and height, and the sides it
   * shows above its lower neighbours, coloured as the soil under that top. Far blocks fade into
   * the {@link Haze}.
   *
   * @return the ground meshes by colour
   */
  static ColourBatch ground() {
    ColourBatch batch = new ColourBatch();
    double half = TownBuilder.TERRAIN_HALF_SIZE;
    for (int zone = 0; zone < 3; zone++) {
      double cell = cellSize(zone);
      double limit = zone == 0 ? INNER_HALF : zone == 1 ? MIDDLE_HALF : half;
      for (double x0 = -limit; x0 < limit - 1e-9; x0 += cell) {
        for (double y0 = -limit; y0 < limit - 1e-9; y0 += cell) {
          double cx = x0 + cell / 2;
          double cy = y0 + cell / 2;
          if (zone(cx, cy) == zone) {
            block(batch, x0, y0, Math.min(cell, limit - x0), Math.min(cell, limit - y0));
          }
        }
      }
    }
    return batch;
  }

  /**
   * Builds the water: a flat top at {@link Landscape#WATER_LEVEL} over every block that lies
   * under it, so the water fills the river's blocks exactly.
   *
   * @return the water mesh
   */
  static MeshBuilder water() {
    MeshBuilder b = new MeshBuilder();
    double half = TownBuilder.TERRAIN_HALF_SIZE;
    for (int zone = 0; zone < 3; zone++) {
      double cell = cellSize(zone);
      double limit = zone == 0 ? INNER_HALF : zone == 1 ? MIDDLE_HALF : half;
      for (double x0 = -limit; x0 < limit - 1e-9; x0 += cell) {
        // the river runs north to south, so only blocks near its line can be under water
        for (double y0 = -limit; y0 < limit - 1e-9; y0 += cell) {
          double cx = x0 + cell / 2;
          double cy = y0 + cell / 2;
          if (zone(cx, cy) == zone && Landscape.riverDistance(cx, cy) < Landscape.RIVER_BANK
              + cell && underWater(cx, cy)) {
            double z = Landscape.WATER_LEVEL;
            b.face(new double[][] {{x0, y0, z}, {x0 + cell, y0, z}, {x0 + cell, y0 + cell, z},
                {x0, y0 + cell, z}}, UP);
          }
        }
      }
    }
    return b;
  }

  private static void block(ColourBatch batch, double x0, double y0, double w, double d) {
    double cx = x0 + w / 2;
    double cy = y0 + d / 2;
    double top = blockTop(cx, cy);
    int surface = TownBuilder.groundColour(cx, cy, top);
    int shade = shadeIndex(x0, y0);
    int haze = Haze.step(cx, cy);
    batch.builder(Haze.apply(shaded(surface, shade), haze)).face(new double[][] {
        {x0, y0, top}, {x0 + w, y0, top}, {x0 + w, y0 + d, top}, {x0, y0 + d, top}}, UP);
    int soil = soilUnder(surface);
    for (double[] n : SIDES) {
      double nx = cx + n[0] * (w / 2 + 0.5);
      double ny = cy + n[1] * (d / 2 + 0.5);
      double bottom;
      if (Math.max(Math.abs(nx), Math.abs(ny)) >= TownBuilder.TERRAIN_HALF_SIZE) {
        bottom = WORLD_FLOOR; // the edge of the world
      } else {
        bottom = blockTop(nx, ny);
        if (zone(nx, ny) != zone(cx, cy)) {
          // blocks of another size do not line up: reach down far enough to close any gap
          bottom -= STEPS[Math.max(zone(nx, ny), zone(cx, cy))];
        }
      }
      if (bottom >= top) {
        continue;
      }
      batch.builder(Haze.apply(shaded(soil, shade), haze))
          .face(side(x0, y0, w, d, n, top, bottom), n);
    }
  }

  /** The four corners of one side of a block, the one facing along {@code n}. */
  private static double[][] side(double x0, double y0, double w, double d, double[] n,
      double top, double bottom) {
    double x1 = x0 + w;
    double y1 = y0 + d;
    if (n[0] > 0) {
      return new double[][] {{x1, y0, bottom}, {x1, y1, bottom}, {x1, y1, top}, {x1, y0, top}};
    }
    if (n[0] < 0) {
      return new double[][] {{x0, y1, bottom}, {x0, y0, bottom}, {x0, y0, top}, {x0, y1, top}};
    }
    if (n[1] > 0) {
      return new double[][] {{x1, y1, bottom}, {x0, y1, bottom}, {x0, y1, top}, {x1, y1, top}};
    }
    return new double[][] {{x0, y0, bottom}, {x1, y0, bottom}, {x1, y0, top}, {x0, y0, top}};
  }

  /**
   * Returns the soil shown on a block's sides under a given top colour: earth under grass and
   * fields, and the same stone, sand or snow otherwise.
   *
   * @param surface the top colour
   * @return the side colour
   */
  static int soilUnder(int surface) {
    if (surface == TownBuilder.GRASS || surface == TownBuilder.FIELD) {
      return TownBuilder.DIRT;
    }
    if (surface == TownBuilder.SNOW) {
      return TownBuilder.ROCK;
    }
    return surface;
  }

  /** One of three shades, from a repeatable hash of the block's corner. */
  private static int shadeIndex(double x0, double y0) {
    int h = (int) Math.floor(x0) * 73_856_093 ^ (int) Math.floor(y0) * 19_349_663;
    h ^= h >>> 15;
    return Math.floorMod(h, SHADES.length);
  }

  /**
   * Makes a colour a little lighter or darker.
   *
   * @param rgb the colour as 0xRRGGBB
   * @param shade which of the shades, 0 for the colour itself
   * @return the shaded colour
   */
  static int shaded(int rgb, int shade) {
    double k = SHADES[Math.floorMod(shade, SHADES.length)];
    int r = (int) Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
    int g = (int) Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
    int b = (int) Math.min(255, Math.round((rgb & 0xFF) * k));
    return (r << 16) | (g << 8) | b;
  }
}
