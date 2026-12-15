package dronesimulation.view.scene;

import dronesimulation.model.Vector3D;
import dronesimulation.model.obstacles.BoxObstacle;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.SphereObstacle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Builds the still parts of the 3D scene as meshes, one per colour: the landscape with its
 * river and forest, the streets and gardens, every building, and the clouds. Nothing here
 * moves, so it is built once per set of obstacles.
 *
 * <p>Everything is made of blocks, for a pixel-game look: the ground steps in whole blocks
 * ({@link VoxelTerrain}), roofs are stairs of blocks, trees are stacks of cubes and towers
 * have rows of square windows. The colours are bright and flat.
 */
public final class TownBuilder {

  /** Half the side of the square of land drawn, in m. */
  public static final double TERRAIN_HALF_SIZE = 3000;
  /** Colour of water, drawn see-through. */
  public static final int WATER = 0x3B8FE0;

  static final int GRASS = 0x5DB83F;
  static final int FIELD = 0x7CCB4E;
  static final int DIRT = 0x8A5A34;
  static final int SAND = 0xE6CF88;
  static final int ROCK = 0x8D8D9B;
  static final int SNOW = 0xF4F4F4;
  static final int ROAD = 0x4A4E5C;
  static final int SIDEWALK = 0xBDB8AA;
  static final int LANE_LINE = 0xFFE38A;
  static final int TRUNK = 0x6B4226;
  static final int LEAF = 0x38B764;
  static final int CONIFER = 0x257154;
  static final int CLOUD = 0xF4F4F4;
  static final int WINDOW = 0x29366F;
  static final int LIT_WINDOW = 0xFFCD75;
  static final int[] BUILDING_COLOURS = {0xC2C3C7, 0x94B0C2, 0xD9CBA8, 0xA9B8A0, 0xC4B2C9};
  static final int[] HOUSE_WALLS = {0xF4E4C1, 0xB6D3E8, 0xCDE3A8, 0xF7F2E8, 0xFFD98A, 0xE8B9A0};
  static final int SHOP_WALL = 0xF2E3C6;
  static final int SHOP_TRIM = 0x7A4E2D;
  static final int SHOP_ROOF = 0x9A9DA8;
  static final int AWNING_RED = 0xD94B4B;
  static final int AWNING_WHITE = 0xF7F2E8;
  static final int SHOP_GLASS = 0x8FC7E8;
  static final int SHOP_SIGN = 0x2E7D5B;
  static final int LOADING_PAD = 0xFFCD75;

  /** How far in front of a shop its loading pad is, in m: where delivery drones land. */
  public static final double SHOP_PAD_OFFSET = 5;

  static final int[] HOUSE_ROOFS = {0xB13E53, 0x3B5DC9, 0x5D275D, 0xEF7D57};

  /** How tall one floor of a tower is, for its rows of windows, in m. */
  static final double FLOOR_HEIGHT = 3.5;
  /** How tall one step of a stepped roof is at most, in m. */
  static final double ROOF_STEP = 0.7;

  private static final float[] CUBE =
      new MeshBuilder().box(Mat4.translation(0, 0, 0.5), 1, 1, 1).toArray();
  private static final float[] STREET = new MeshBuilder().plane(Mat4.identity(), 1, 1)
      .toArray();

  private TownBuilder() {
    // static builders only
  }

  /**
   * Builds the landscape: the ground as blocks coloured by height and place, the forest and the
   * clouds. It does not depend on the world, so it can be built once.
   *
   * @return the meshes by colour
   */
  public static ColourBatch landscape() {
    ColourBatch batch = VoxelTerrain.ground();
    float[] identity = Mat4.identity();
    Landscape.hazedForest(TRUNK, LEAF, CONIFER).meshes()
        .forEach((rgb, mesh) -> batch.add(rgb, mesh.toArray(), identity));
    batch.add(CLOUD, clouds().toArray(), identity);
    return batch;
  }

  /**
   * Builds the clouds: flat clusters of white blocks high over the land around the town, placed
   * the same way every time.
   *
   * @return the clouds
   */
  static MeshBuilder clouds() {
    MeshBuilder b = new MeshBuilder();
    Random random = new Random(11);
    for (int i = 0; i < 26; i++) {
      double angle = random.nextDouble() * Math.PI * 2;
      double r = 350 + random.nextDouble() * 1300;
      double x = Math.cos(angle) * r;
      double y = Math.sin(angle) * r;
      double z = 140 + random.nextDouble() * 90;
      double size = 14 + random.nextDouble() * 16;
      int puffs = 3 + random.nextInt(4);
      for (int p = 0; p < puffs; p++) {
        double px = x + (random.nextDouble() - 0.5) * size * 2.4;
        double py = y + (random.nextDouble() - 0.5) * size * 1.4;
        double w = size * (0.8 + random.nextDouble() * 0.6);
        b.box(Mat4.translation(px, py, z + (p % 2) * size * 0.3), w, w * 0.7, size * 0.45);
      }
    }
    return b;
  }

  /**
   * Builds the river's water surface: a flat top over every ground block under the water.
   *
   * @return the water mesh
   */
  public static MeshBuilder water() {
    return VoxelTerrain.water();
  }

  /**
   * Picks the ground colour for a spot.
   *
   * @param x the x in m
   * @param y the y in m
   * @param z the ground height in m
   * @return the colour as 0xRRGGBB
   */
  static int groundColour(double x, double y, double z) {
    if (Landscape.riverDistance(x, y) < Landscape.RIVER_BANK + 1 && z < 0.5) {
      return SAND;
    }
    if (z > 230) {
      return SNOW;
    }
    if (z > 110) {
      return ROCK;
    }
    return Math.hypot(x, y) < Landscape.FLAT_RADIUS ? FIELD : GRASS;
  }

  /**
   * Builds the town: streets between the houses, gardens, and every obstacle.
   *
   * @param obstacles the world's obstacles
   * @return the meshes by colour
   */
  public static ColourBatch town(List<? extends Obstacle> obstacles) {
    ColourBatch batch = new ColourBatch();
    List<Building> buildings = Scenery.buildings(obstacles);
    List<Neighbourhood.Street> streets = Neighbourhood.streets(buildings);
    for (Neighbourhood.Street st : streets) {
      street(batch, st);
    }
    List<Yard.Item> yards = new ArrayList<>();
    int index = 0;
    for (Obstacle o : obstacles) {
      if (o instanceof Building b && b.style() == Building.Style.HOUSE) {
        HousePlan plan = HousePlan.of(b, streets);
        house(batch, plan);
        yards.addAll(Yard.of(plan));
      } else if (o instanceof Building b && b.style() == Building.Style.SHOP) {
        shop(batch, b);
      } else if (o instanceof Building b) {
        box(batch, b.min(), b.max(), BUILDING_COLOURS[index % BUILDING_COLOURS.length]);
        windows(batch, b.min(), b.max(), index);
      } else if (o instanceof SphereObstacle ball) {
        blockBall(batch, ball.getCenter(), ball.getRadius(),
            BUILDING_COLOURS[index % BUILDING_COLOURS.length]);
      } else if (o instanceof BoxObstacle b) {
        box(batch, b.getMin(), b.getMax(), BUILDING_COLOURS[index % BUILDING_COLOURS.length]);
      }
      index++;
    }
    for (Yard.Item item : yards) {
      gardenItem(batch, item);
    }
    return batch;
  }

  /**
   * A shop: cream walls under a grey flat roof, a big window and a door behind a striped
   * awning on its front (the north side, +y), a green sign above the awning, and a yellow
   * loading pad in front where delivery drones land.
   */
  private static void shop(ColourBatch batch, Building b) {
    Vector3D min = b.min();
    Vector3D max = b.max();
    double top = max.z();
    double cx = (min.x() + max.x()) / 2;
    double front = max.y();
    box(batch, min, max, SHOP_WALL);
    batch.add(SHOP_ROOF, CUBE, footprint(min.x() - 0.2, min.y() - 0.2, max.x() + 0.2,
        max.y() + 0.2, top - 0.3, 0.3));
    batch.add(SHOP_GLASS, CUBE, footprint(min.x() + 1, front, max.x() - 1, front + 0.08, 0.7,
        2.0));
    batch.add(SHOP_TRIM, CUBE, footprint(cx - 0.7, front, cx + 0.7, front + 0.12, 0, 2.5));
    int stripe = 0;
    for (double a = min.x(); a < max.x() - 1e-9; a += 1, stripe++) {
      batch.add(stripe % 2 == 0 ? AWNING_RED : AWNING_WHITE, CUBE,
          footprint(a, front, Math.min(a + 1, max.x()), front + 1.6, 2.9, 0.2));
    }
    batch.add(SHOP_SIGN, CUBE, footprint(min.x() + 2, front, max.x() - 2, front + 0.15, 3.25,
        Math.max(0.4, top - 3.25 - 0.45)));
    double padY = front + SHOP_PAD_OFFSET;
    batch.add(LOADING_PAD, CUBE, footprint(cx - 1.8, padY - 1.8, cx + 1.8, padY + 1.8, 0.02,
        0.05));
    batch.add(SHOP_TRIM, CUBE, footprint(cx - 1.2, padY - 1.2, cx + 1.2, padY + 1.2, 0.03,
        0.05));
    batch.add(LOADING_PAD, CUBE, footprint(cx - 0.8, padY - 0.8, cx + 0.8, padY + 0.8, 0.04,
        0.05));
  }

  /** A street: sidewalks along both edges, asphalt between them and a dashed centre line. */
  private static void street(ColourBatch batch, Neighbourhood.Street st) {
    double x0 = st.x0();
    double y0 = st.y0();
    double x1 = st.x1();
    double y1 = st.y1();
    boolean alongX = x1 - x0 >= y1 - y0;
    double kerb = Math.min(1.4, Math.min(x1 - x0, y1 - y0) / 5);
    batch.add(SIDEWALK, STREET, footprint(x0, y0, x1, y1, 0.03, 1));
    if (alongX) {
      batch.add(ROAD, STREET, footprint(x0, y0 + kerb, x1, y1 - kerb, 0.05, 1));
    } else {
      batch.add(ROAD, STREET, footprint(x0 + kerb, y0, x1 - kerb, y1, 0.05, 1));
    }
    double dash = 2.5;
    double half = 0.12;
    double start = alongX ? x0 : y0;
    double end = alongX ? x1 : y1;
    double centre = alongX ? (y0 + y1) / 2 : (x0 + x1) / 2;
    for (double a = start + 1.5; a + dash <= end - 1.5; a += 2 * dash) {
      batch.add(LANE_LINE, STREET, alongX
          ? footprint(a, centre - half, a + dash, centre + half, 0.07, 1)
          : footprint(centre - half, a, centre + half, a + dash, 0.07, 1));
    }
  }

  private static void box(ColourBatch batch, Vector3D min, Vector3D max, int colour) {
    batch.add(colour, CUBE, footprint(min.x(), min.y(), max.x(), max.y(), min.z(),
        max.z() - min.z()));
  }

  /**
   * Puts rows of square windows on every side of a tower, one row per floor; a few are lit.
   */
  private static void windows(ColourBatch batch, Vector3D min, Vector3D max, int seed) {
    double height = max.z() - min.z();
    int floors = (int) Math.floor(height / FLOOR_HEIGHT);
    double size = 1.2;
    double depth = 0.12;
    for (int f = 0; f < floors; f++) {
      double z = min.z() + f * FLOOR_HEIGHT + 1.2;
      if (z + size > max.z() - 0.6) {
        break;
      }
      for (int side = 0; side < 4; side++) {
        boolean alongX = side < 2;
        double from = alongX ? min.x() : min.y();
        double to = alongX ? max.x() : max.y();
        int count = (int) Math.floor((to - from - 1) / 2.6);
        double gap = (to - from - count * size) / (count + 1);
        for (int w = 0; w < count; w++) {
          double a = from + gap + w * (size + gap);
          int colour = lit(seed, f, side, w) ? LIT_WINDOW : WINDOW;
          if (alongX) {
            double y = side == 0 ? min.y() - depth : max.y();
            batch.add(colour, CUBE, footprint(a, y, a + size, y + depth, z, size));
          } else {
            double x = side == 2 ? min.x() - depth : max.x();
            batch.add(colour, CUBE, footprint(x, a, x + depth, a + size, z, size));
          }
        }
      }
    }
  }

  /** About one window in six is lit, the same ones every time. */
  static boolean lit(int seed, int floor, int side, int column) {
    int h = seed * 31 + floor * 131 + side * 17 + column * 7919;
    h ^= h >>> 7;
    return Math.floorMod(h * 0x9E3779B1, 6) == 0;
  }

  /** A ball as the cubes of a block grid that lie inside it. */
  private static void blockBall(ColourBatch batch, Vector3D c, double radius, int colour) {
    double cube = Math.max(0.25, radius / 3);
    int n = (int) Math.ceil(radius / cube);
    for (int i = -n; i < n; i++) {
      for (int j = -n; j < n; j++) {
        for (int k = -n; k < n; k++) {
          double x = (i + 0.5) * cube;
          double y = (j + 0.5) * cube;
          double z = (k + 0.5) * cube;
          if (x * x + y * y + z * z <= radius * radius) {
            batch.add(colour, CUBE, footprint(c.x() + x - cube / 2, c.y() + y - cube / 2,
                c.x() + x + cube / 2, c.y() + y + cube / 2, c.z() + z - cube / 2, cube));
          }
        }
      }
    }
  }

  private static void house(ColourBatch batch, HousePlan p) {
    double top = p.house().max().z();
    double eaves = p.eaves();
    int wall = HOUSE_WALLS[p.wallColour(HOUSE_WALLS.length)];
    int roof = HOUSE_ROOFS[p.roofColour(HOUSE_ROOFS.length)];
    double[] m = p.main();
    float[] at = body(batch, m, eaves, top - eaves, p.ridgeAlongX(), p.roof(), wall, roof);
    if (p.chimney()) {
      boolean alongX = p.ridgeAlongX();
      double length = alongX ? m[2] - m[0] : m[3] - m[1];
      double across = alongX ? m[3] - m[1] : m[2] - m[0];
      double roofHeight = top - eaves;
      double base = roofHeight * 0.45;
      batch.add(0x8E4B3B, CUBE, Mat4.mul(at, Mat4.translation(length * 0.28, across * 0.2, base),
          Mat4.scale(0.8, 0.8, roofHeight + 0.9 - base)));
    }
    if (p.garage() != null) {
      body(batch, p.garage(), HousePlan.GARAGE_EAVES, HousePlan.GARAGE_ROOF, p.frontY() != 0,
          HousePlan.Roof.SIDE_GABLE, wall, roof);
    }
    if (p.porch() != null) {
      porch(batch, p);
    }
  }

  private static float[] body(ColourBatch batch, double[] f, double eaves, double roofHeight,
      boolean ridgeAlongX, HousePlan.Roof type, int wall, int roof) {
    double w = f[2] - f[0];
    double d = f[3] - f[1];
    double cx = (f[0] + f[2]) / 2;
    double cy = (f[1] + f[3]) / 2;
    batch.add(wall, CUBE, footprint(f[0], f[1], f[2], f[3], 0, eaves));
    double length = ridgeAlongX ? w : d;
    double across = ridgeAlongX ? d : w;
    float[] at = Mat4.mul(Mat4.translation(cx, cy, eaves),
        Mat4.rotationZ(ridgeAlongX ? 0 : Math.PI / 2));
    steppedRoof(batch, at, length, across, roofHeight, type == HousePlan.Roof.HIP, roof);
    return at;
  }

  /**
   * A roof as a stair of blocks, each step narrower than the one below: a gable roof keeps its
   * length, a hip roof also steps in at the ends.
   *
   * @param at where the roof's base centre is, with the ridge along local x
   */
  static void steppedRoof(ColourBatch batch, float[] at, double length, double across,
      double height, boolean hip, int colour) {
    int steps = Math.max(2, (int) Math.ceil(height / ROOF_STEP - 1e-9));
    double stepHeight = height / steps;
    double fullLength = length + 0.6;
    double fullAcross = across + 0.9;
    for (int k = 0; k < steps; k++) {
      double shrink = (double) k / steps;
      double a = fullAcross * (1 - shrink);
      double l = hip ? fullLength - (fullAcross - a) : fullLength;
      if (a <= 0.05 || l <= 0.05) {
        break;
      }
      batch.add(colour, CUBE, Mat4.mul(at, Mat4.mul(Mat4.translation(0, 0, k * stepHeight),
          Mat4.scale(l, a, stepHeight))));
    }
  }

  private static void gardenItem(ColourBatch batch, Yard.Item i) {
    double w = i.x1() - i.x0();
    double d = i.y1() - i.y0();
    double cx = (i.x0() + i.x1()) / 2;
    double cy = (i.y0() + i.y1()) / 2;
    float[] at = Mat4.translation(cx, cy, 0);
    float[] fitted = footprint(i.x0(), i.y0(), i.x1(), i.y1(), 0, i.height());
    switch (i.kind()) {
      case PATH -> batch.add(0xC9C1AF, CUBE, fitted);
      case DRIVEWAY -> batch.add(0xAFADA7, CUBE, fitted);
      case FENCE -> batch.add(0xF3F1EA, CUBE, fitted);
      case SHRUB -> batch.add(0x2F8F4E, CUBE, fitted);
      case TREE -> {
        double h = i.height();
        batch.add(TRUNK, CUBE, Mat4.mul(at, Mat4.scale(0.4, 0.4, h * 0.45)));
        batch.add(LEAF, CUBE, Mat4.mul(Mat4.translation(cx, cy, h * 0.35),
            Mat4.scale(w, d, h * 0.45)));
        batch.add(LEAF, CUBE, Mat4.mul(Mat4.translation(cx, cy, h * 0.8),
            Mat4.scale(w * 0.6, d * 0.6, h * 0.2)));
      }
      case MAILBOX -> {
        batch.add(0x3B3B3B, CUBE, Mat4.mul(at, Mat4.scale(0.08, 0.08, i.height() - 0.25)));
        batch.add(0x2F5D8A, CUBE, Mat4.mul(Mat4.translation(cx, cy, i.height() - 0.25),
            Mat4.scale(w, d, 0.25)));
      }
      default -> {
        // nothing else grows in a garden
      }
    }
  }

  private static void porch(ColourBatch batch, HousePlan p) {
    double[] r = p.porch();
    double w = r[2] - r[0];
    double d = r[3] - r[1];
    double cx = (r[0] + r[2]) / 2;
    double cy = (r[1] + r[3]) / 2;
    int white = 0xF1F0EC;
    batch.add(0xB9B4AA, CUBE, Mat4.mul(Mat4.translation(cx, cy, 0), Mat4.scale(w, d, 0.15)));
    batch.add(white, CUBE, Mat4.mul(Mat4.translation(cx, cy, HousePlan.PORCH_HEIGHT),
        Mat4.scale(w + 0.2, d + 0.2, 0.16)));
    double edgeX = p.frontX() < 0 ? r[0] + 0.15 : p.frontX() > 0 ? r[2] - 0.15 : 0;
    double edgeY = p.frontY() < 0 ? r[1] + 0.15 : p.frontY() > 0 ? r[3] - 0.15 : 0;
    for (int side = -1; side <= 1; side += 2) {
      double px = p.frontX() != 0 ? edgeX : cx + side * (w / 2 - 0.15);
      double py = p.frontY() != 0 ? edgeY : cy + side * (d / 2 - 0.15);
      batch.add(white, CUBE, Mat4.mul(Mat4.translation(px, py, 0),
          Mat4.scale(0.16, 0.16, HousePlan.PORCH_HEIGHT)));
    }
  }

  /**
   * Returns the transform that stretches a unit cube standing on its base over a rectangle.
   *
   * @param x0 the smallest x
   * @param y0 the smallest y
   * @param x1 the largest x
   * @param y1 the largest y
   * @param z the base height
   * @param h the height
   * @return the transform
   */
  static float[] footprint(double x0, double y0, double x1, double y1, double z, double h) {
    return Mat4.mul(Mat4.translation((x0 + x1) / 2, (y0 + y1) / 2, z),
        Mat4.scale(x1 - x0, y1 - y0, h));
  }
}
