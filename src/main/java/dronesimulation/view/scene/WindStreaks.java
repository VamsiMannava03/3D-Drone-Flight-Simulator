package dronesimulation.view.scene;

import dronesimulation.model.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Wind drawn the way a wind icon draws it: gusts of air that drift with the wind, each a long
 * line that ends in a curl, with short dashes running beside it. They point the way the wind
 * blows, grow longer in a stronger wind, and turn with the gusts.
 *
 * <p>The gusts fill a box around the camera's target and wrap round inside it, so there are
 * always some in view. They move with simulated time, so they stop when the simulation is paused
 * and speed up with it. Each lives a few seconds, growing in and fading out, then starts again
 * somewhere else. Half of them curl upwards and half downwards, like the two lines of the icon.
 *
 * <p>To give them some character, a gust rolls its curl up as it appears and unrolls it as it
 * fades, its line stretches out behind it as it grows, and it bobs gently up and down as it
 * drifts.
 *
 * <p>Plain Java, so it can be tested without a screen; the 3D view turns the gusts into a mesh.
 */
final class WindStreaks {

  /** How many gusts there are. */
  static final int COUNT = 38;
  /** Half the width of the box, in m, across the ground. */
  static final double HALF_WIDTH = 80;
  /** The lowest gust height, in m. */
  static final double LOW = 4;
  /** The highest gust height, in m. */
  static final double HIGH = 40;
  /** How many seconds of wind a gust's line spans at its average length. */
  static final double LINE_SECONDS = 1.8;
  /** The shortest and longest line, in m, before each gust's own length factor. */
  static final double MIN_LINE = 5;
  static final double MAX_LINE = 18;
  /** The curl's radius as a share of the line's length. */
  static final double CURL_SHARE = 0.17;
  /** How far round the curl turns, in radians: three quarters of a circle and a bit. */
  static final double CURL_TURN = 1.45 * Math.PI;
  /** How many straight pieces the curl is drawn with. */
  static final int CURL_PIECES = 12;
  /** The shortest and longest life of a gust, in s. */
  static final double MIN_LIFE = 3;
  static final double MAX_LIFE = 7;
  /** How far round a curl is rolled when a gust is just born or about to go, as a share. */
  static final double CURL_START = 0.35;
  /** How far a gust bobs up and down, in m, and how fast, in radians per second. */
  static final double BOB = 0.5;
  static final double BOB_RATE = 1.3;
  /** Below this speed across the ground, in m/s, no gusts are drawn. */
  static final double CALM = 0.05;

  private final Random random;
  private final Gust[] gusts = new Gust[COUNT];

  /** One gust: where its curl starts, how old it is, and how it is drawn. */
  private static final class Gust {
    final double[] at = new double[3];
    double age;
    double life;
    /** +1 to curl upwards, -1 to curl downwards. */
    int curl;
    /** Its line's length as a share of the average. */
    double length;
    /** Which dashes it has beside its line: 1 or 2. */
    int dashes;
    /** Where in its bob it starts, in radians. */
    double phase;
  }

  /**
   * Scatters the gusts in a box around a point. The same seed always scatters them the same.
   *
   * @param centre the middle of the box {x, y, z}; only x and y are used
   * @param seed the scatter's seed
   */
  WindStreaks(double[] centre, long seed) {
    random = new Random(seed);
    for (int i = 0; i < COUNT; i++) {
      gusts[i] = new Gust();
      spawn(gusts[i], centre);
      gusts[i].curl = i % 2 == 0 ? 1 : -1;
      // already part way through their lives, so they do not all fade in together
      gusts[i].age = random.nextDouble() * gusts[i].life;
    }
  }

  private void spawn(Gust g, double[] centre) {
    g.at[0] = centre[0] + (random.nextDouble() * 2 - 1) * HALF_WIDTH;
    g.at[1] = centre[1] + (random.nextDouble() * 2 - 1) * HALF_WIDTH;
    g.at[2] = LOW + random.nextDouble() * (HIGH - LOW);
    g.age = 0;
    g.life = MIN_LIFE + random.nextDouble() * (MAX_LIFE - MIN_LIFE);
    g.length = 0.7 + random.nextDouble() * 0.6;
    g.dashes = 1 + random.nextInt(2);
    g.phase = random.nextDouble() * 2 * Math.PI;
  }

  /**
   * Carries every gust with the wind, ages it (starting it again elsewhere once its life is
   * over), then wraps it back into the box around the centre.
   *
   * @param wind the air velocity in m/s
   * @param seconds how much simulated time has passed; nothing moves if it is not positive
   * @param centre the middle of the box {x, y, z}, such as the camera's target
   */
  void advance(Vector3D wind, double seconds, double[] centre) {
    if (!(seconds > 0) || !Double.isFinite(seconds)) {
      return;
    }
    for (Gust g : gusts) {
      g.at[0] += wind.x() * seconds;
      g.at[1] += wind.y() * seconds;
      g.at[2] += wind.z() * seconds;
      g.age += seconds;
      if (g.age >= g.life) {
        spawn(g, centre);
      }
      g.at[0] = wrap(g.at[0], centre[0] - HALF_WIDTH, 2 * HALF_WIDTH);
      g.at[1] = wrap(g.at[1], centre[1] - HALF_WIDTH, 2 * HALF_WIDTH);
      g.at[2] = wrap(g.at[2], LOW, HIGH - LOW);
    }
  }

  /** How strongly a gust shows, 0 to 1: it grows in at birth and fades out at the end. */
  static double strength(double age, double life) {
    return Math.max(0, Math.sin(Math.PI * Math.clamp(age / life, 0, 1)));
  }

  /** The length of a gust's line, in m, for a wind speed across the ground. */
  static double lineLength(double speed) {
    return Math.clamp(speed * LINE_SECONDS, MIN_LINE, MAX_LINE);
  }

  /**
   * Returns the lines of every gust, as points {x, y, z}. Each gust gives, in order, its line
   * with the curl on its end (the line runs downwind to the curl's start, which is where the
   * gust is, give or take its bob), then its one or two dashes, beside the line on the side away
   * from the curl. A gust in full strength has its full line and curl; a young or fading one a
   * shorter line and a looser curl. Calm air, or air moving only up or down, gives none.
   *
   * @param wind the air velocity in m/s
   * @param time the simulated time now, in s, for the bob
   * @return one list of lines per gust, in the gusts' order
   */
  List<List<List<double[]>>> shapes(Vector3D wind, double time) {
    double speed = Math.hypot(wind.x(), wind.y());
    if (speed < CALM) {
      return List.of();
    }
    double[] along = {wind.x() / speed, wind.y() / speed};
    List<List<List<double[]>>> out = new ArrayList<>(COUNT);
    for (Gust g : gusts) {
      double full = lineLength(speed) * g.length;
      double radius = full * CURL_SHARE;
      double grown = strength(g.age, g.life);
      double length = full * (0.4 + 0.6 * grown);
      double roll = CURL_TURN * (CURL_START + (1 - CURL_START) * grown);
      double bob = BOB * Math.sin(BOB_RATE * time + g.phase);
      List<double[]> line = new ArrayList<>(CURL_PIECES + 2);
      line.add(at(g, along, -length, bob));
      // the curl: from the line's end, forward, round over (or under) and back
      for (int k = 0; k <= CURL_PIECES; k++) {
        double turn = roll * k / CURL_PIECES;
        line.add(at(g, along, radius * Math.sin(turn),
            bob + g.curl * radius * (1 - Math.cos(turn))));
      }
      double side = bob - g.curl * radius * 0.9;
      List<List<double[]>> shape = new ArrayList<>(3);
      shape.add(line);
      shape.add(List.of(at(g, along, -length * 0.95, side), at(g, along, -length * 0.6, side)));
      if (g.dashes == 2) {
        shape.add(List.of(at(g, along, -length * 0.42, side), at(g, along, -length * 0.1, side)));
      }
      out.add(shape);
    }
    return out;
  }

  /** A point of a gust: so far downwind of it and so far above it. */
  private static double[] at(Gust g, double[] along, double forward, double up) {
    return new double[] {g.at[0] + along[0] * forward, g.at[1] + along[1] * forward,
        g.at[2] + up};
  }

  /**
   * Adds the gusts to a mesh as ribbons of even width that thin out as a gust is born and fades.
   *
   * @param out where the ribbons go
   * @param wind the air velocity in m/s
   * @param time the simulated time now, in s
   * @param width the ribbon width in m at full strength
   */
  void draw(MeshBuilder out, Vector3D wind, double time, double width) {
    List<List<List<double[]>>> all = shapes(wind, time);
    for (int i = 0; i < all.size(); i++) {
      double w = width * strength(gusts[i].age, gusts[i].life);
      if (w <= 0) {
        continue;
      }
      for (List<double[]> line : all.get(i)) {
        Lines.polyline(out, line, w);
      }
    }
  }

  /** Returns the gusts' positions, for tests. */
  double[][] specks() {
    double[][] copy = new double[COUNT][];
    for (int i = 0; i < COUNT; i++) {
      copy[i] = gusts[i].at.clone();
    }
    return copy;
  }

  /** Returns the gusts' ages as a share of their lives, for tests. */
  double[] ages() {
    double[] out = new double[COUNT];
    for (int i = 0; i < COUNT; i++) {
      out[i] = gusts[i].age / gusts[i].life;
    }
    return out;
  }

  /** Puts a value into {@code [start, start + span)}; one already inside is kept exactly. */
  static double wrap(double value, double start, double span) {
    if (value >= start && value < start + span) {
      return value;
    }
    double offset = (value - start) % span;
    return start + (offset < 0 ? offset + span : offset);
  }
}
