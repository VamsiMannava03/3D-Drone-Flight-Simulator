package dronesimulation.view.scene;

import dronesimulation.model.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Specks of air that drift with the wind, drawn as soft streaks so the wind can be seen. They
 * fill a box around the camera's target and wrap round inside it, so there are always some in
 * view. They move with simulated time, so they stop when the simulation is paused and speed up
 * with it, and they follow the gusts as the wind changes.
 *
 * <p>To look like moving air rather than a grid of dashes, each speck is a little different: it
 * sways across the wind with its own rhythm, so its streak curves; its streak has its own length
 * and tapers from head to tail; and it lives a few seconds, growing in and fading out, then
 * starts again somewhere else.
 *
 * <p>Plain Java, so it can be tested without a screen; the 3D view turns the streaks into a mesh.
 */
final class WindStreaks {

  /** How many specks there are. */
  static final int COUNT = 110;
  /** Half the width of the box, in m, across the ground. */
  static final double HALF_WIDTH = 80;
  /** The lowest speck height, in m. */
  static final double LOW = 4;
  /** The highest speck height, in m. */
  static final double HIGH = 45;
  /** How many seconds of travel a streak's tail shows, at its average length. */
  static final double TAIL_SECONDS = 3;
  /** The shortest tail in m, so gentle air still shows which way it moves. */
  static final double MIN_TAIL = 3;
  /** How many pieces a streak is drawn with, so it can curve and taper. */
  static final int PIECES = 8;
  /** How far a speck sways across the wind, as a share of the wind speed in m/s. */
  static final double SWAY = 0.3;
  /** The shortest and longest life of a speck, in s. */
  static final double MIN_LIFE = 2.5;
  static final double MAX_LIFE = 6;

  private final Random random;
  private final Speck[] specks = new Speck[COUNT];

  /** One speck: where it is, how old, and what makes it unlike the others. */
  private static final class Speck {
    final double[] at = new double[3];
    double age;
    double life;
    /** How fast it sways, in radians per second, and where in the sway it starts. */
    double rate;
    double phase;
    /** Its streak's length, as a share of the average. */
    double length;
  }

  /**
   * Scatters the specks in a box around a point. The same seed always scatters them the same.
   *
   * @param centre the middle of the box {x, y, z}; only x and y are used
   * @param seed the scatter's seed
   */
  WindStreaks(double[] centre, long seed) {
    random = new Random(seed);
    for (int i = 0; i < COUNT; i++) {
      specks[i] = new Speck();
      spawn(specks[i], centre);
      // already part way through their lives, so they do not all fade in together
      specks[i].age = random.nextDouble() * specks[i].life;
    }
  }

  private void spawn(Speck s, double[] centre) {
    s.at[0] = centre[0] + (random.nextDouble() * 2 - 1) * HALF_WIDTH;
    s.at[1] = centre[1] + (random.nextDouble() * 2 - 1) * HALF_WIDTH;
    s.at[2] = LOW + random.nextDouble() * (HIGH - LOW);
    s.age = 0;
    s.life = MIN_LIFE + random.nextDouble() * (MAX_LIFE - MIN_LIFE);
    s.rate = 0.35 + random.nextDouble() * 0.6;
    s.phase = random.nextDouble() * 2 * Math.PI;
    s.length = 0.55 + random.nextDouble() * 0.9;
  }

  /**
   * Carries every speck with the wind and its sway, ages it (starting it again elsewhere once
   * its life is over), then wraps it back into the box around the centre.
   *
   * @param wind the air velocity in m/s
   * @param seconds how much simulated time has passed; nothing moves if it is not positive
   * @param time the simulated time now, in s
   * @param centre the middle of the box {x, y, z}, such as the camera's target
   */
  void advance(Vector3D wind, double seconds, double time, double[] centre) {
    if (!(seconds > 0) || !Double.isFinite(seconds)) {
      return;
    }
    double[] across = across(wind);
    for (Speck s : specks) {
      double sway = sway(s, wind, time) - sway(s, wind, time - seconds);
      s.at[0] += wind.x() * seconds + across[0] * sway;
      s.at[1] += wind.y() * seconds + across[1] * sway;
      s.at[2] += wind.z() * seconds;
      s.age += seconds;
      if (s.age >= s.life) {
        spawn(s, centre);
      }
      s.at[0] = wrap(s.at[0], centre[0] - HALF_WIDTH, 2 * HALF_WIDTH);
      s.at[1] = wrap(s.at[1], centre[1] - HALF_WIDTH, 2 * HALF_WIDTH);
      s.at[2] = wrap(s.at[2], LOW, HIGH - LOW);
    }
  }

  /** How far a speck has swayed across the wind by a time, in m. */
  private static double sway(Speck s, Vector3D wind, double time) {
    double amplitude = SWAY * Math.hypot(wind.x(), wind.y());
    return -amplitude / s.rate * Math.cos(s.rate * time + s.phase);
  }

  /** The unit direction across the wind on the ground, or none in still air. */
  private static double[] across(Vector3D wind) {
    double h = Math.hypot(wind.x(), wind.y());
    return h < 1e-9 ? new double[] {0, 0} : new double[] {-wind.y() / h, wind.x() / h};
  }

  /** How strongly a speck shows, 0 to 1: it grows in at birth and fades out at the end. */
  static double strength(double age, double life) {
    return Math.max(0, Math.sin(Math.PI * Math.clamp(age / life, 0, 1)));
  }

  /**
   * Returns each streak as the points it passed through, head first, back to where the air was
   * about {@link #TAIL_SECONDS} ago (longer or shorter for each speck). Calm air gives none.
   *
   * @param wind the air velocity in m/s
   * @param time the simulated time now, in s
   * @return one list of {@code PIECES + 1} points {x, y, z} per streak
   */
  List<List<double[]>> streaks(Vector3D wind, double time) {
    double speed = wind.magnitude();
    if (speed < 1e-6) {
      return List.of();
    }
    double[] across = across(wind);
    List<List<double[]>> out = new ArrayList<>(COUNT);
    for (Speck s : specks) {
      double seconds = Math.max(MIN_TAIL / speed, TAIL_SECONDS * s.length);
      double now = sway(s, wind, time);
      List<double[]> points = new ArrayList<>(PIECES + 1);
      for (int k = 0; k <= PIECES; k++) {
        double back = seconds * k / PIECES;
        double sway = now - sway(s, wind, time - back);
        points.add(new double[] {s.at[0] - wind.x() * back - across[0] * sway,
            s.at[1] - wind.y() * back - across[1] * sway, s.at[2] - wind.z() * back});
      }
      out.add(points);
    }
    return out;
  }

  /**
   * Adds the streaks to a mesh as ribbons that taper from head to tail and thin out as a speck
   * is born and fades.
   *
   * @param out where the ribbons go
   * @param wind the air velocity in m/s
   * @param time the simulated time now, in s
   * @param width the ribbon width in m at a full-strength head
   */
  void draw(MeshBuilder out, Vector3D wind, double time, double width) {
    List<List<double[]>> all = streaks(wind, time);
    for (int i = 0; i < all.size(); i++) {
      double full = width * strength(specks[i].age, specks[i].life);
      if (full <= 0) {
        continue;
      }
      List<double[]> points = all.get(i);
      for (int k = 0; k < PIECES; k++) {
        Lines.segment(out, points.get(k), points.get(k + 1), full * (1 - (double) k / PIECES));
      }
    }
  }

  /** Returns the specks' positions, for tests. */
  double[][] specks() {
    double[][] copy = new double[COUNT][];
    for (int i = 0; i < COUNT; i++) {
      copy[i] = specks[i].at.clone();
    }
    return copy;
  }

  /** Returns the specks' ages as a share of their lives, for tests. */
  double[] ages() {
    double[] out = new double[COUNT];
    for (int i = 0; i < COUNT; i++) {
      out[i] = specks[i].age / specks[i].life;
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
