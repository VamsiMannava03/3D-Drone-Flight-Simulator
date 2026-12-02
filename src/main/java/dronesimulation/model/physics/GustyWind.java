package dronesimulation.model.physics;

import dronesimulation.model.Vector3D;
import java.util.Objects;
import java.util.Random;

/**
 * A steady base wind plus random gusts on all three axes (Ornstein-Uhlenbeck process).
 *
 * <p>Each gust component is a Gauss-Markov process: it keeps a memory of its last value, is pulled
 * back toward zero with time scale {@code tau}, and gets a random push each sample. Sampled every
 * {@code dt} seconds it follows the exact update
 *
 * <pre>
 *   g(t + dt) = g(t) * exp(-dt / tau) + sigma * sqrt(1 - exp(-2 dt / tau)) * N(0, 1)
 * </pre>
 *
 * <p>so in the long run each component has mean 0, standard deviation {@code sigma}, and the
 * correlation between two values {@code s} seconds apart is {@code exp(-s / tau)}. Gusts start in
 * that steady state, with no warm-up.
 *
 * <p>Horizontal gusts (x and y) use {@code horizontalIntensity}, vertical gusts use
 * {@code verticalIntensity}, which is normally smaller. Air cannot blow into the ground, so the
 * vertical gust fades out linearly below {@link #GROUND_BLEND_HEIGHT} and is zero at the ground.
 * Apart from that the wind is the same everywhere: there is no wind shear or shelter behind
 * obstacles.
 *
 * <p>The time comes from a shared {@link SimulationClock}. All randomness comes from a
 * {@link Random} seeded with the given seed, drawn in a fixed order (x, y, z) once per sample, so
 * the gust at a given time depends only on the seed and the time, never on how often or by how
 * many bodies the wind is asked (FR19). Asking for an earlier time than the last one, for example
 * after the clock was reset, replays the gusts from time zero.
 *
 * <p>Gusts are computed step by step up to the requested time, so asking for a time far ahead of
 * the last one costs one update per {@link #SAMPLE_INTERVAL} in between. In normal use the wind is
 * asked once per step, so each call does at most one update.
 *
 * <p>Not thread-safe: it keeps state between calls, so call it only from the simulation thread.
 * Views should read snapshots instead of asking the wind directly.
 */
public final class GustyWind implements WindField {

  /**
   * Time between two gust samples, in seconds. It is fixed at the standard step of
   * {@link PhysicsConstants#TIME_STEP} and does not depend on the step of the clock.
   */
  public static final double SAMPLE_INTERVAL = PhysicsConstants.TIME_STEP;

  /**
   * Relative margin used when turning a time into a sample number, so that a time such as
   * {@code 0.29}, whose quotient by 0.01 is {@code 28.999999999999996}, still maps to sample 29.
   * A relative margin grows with the time, unlike a fixed one; with this margin every step time
   * {@code k * 0.01} maps to sample {@code k} for all {@code k} up to 10^9 (about 116 days), which
   * was checked exhaustively. A time within that tiny margin below a sample may round up to it.
   */
  static final double ROUNDING_MARGIN = 1e-12;

  /** Height below which vertical gusts fade out, in metres. */
  public static final double GROUND_BLEND_HEIGHT = 10;

  private final Vector3D base;
  private final double horizontalIntensity;
  private final double verticalIntensity;
  private final double timeScale;
  private final long seed;
  private final SimulationClock clock;
  private final double decay;
  private final double noise;

  private Random random;
  private long sample;
  private double gustX;
  private double gustY;
  private double gustZ;

  /**
   * Creates a gusty wind.
   *
   * @param base the steady air velocity in m/s, not {@code null}
   * @param horizontalIntensity the standard deviation of the x and y gusts in m/s, finite and not
   *     negative
   * @param verticalIntensity the standard deviation of the z gust in m/s, finite and not negative
   * @param timeScale how long a gust lasts, {@code tau} in seconds, positive and finite
   * @param seed the seed for the random generator
   * @param clock the shared simulation clock, not {@code null}
   * @throws NullPointerException if the base or the clock is {@code null}
   * @throws IllegalArgumentException if an intensity is negative or not finite, or the time scale
   *     is not positive and finite
   */
  public GustyWind(Vector3D base, double horizontalIntensity, double verticalIntensity,
      double timeScale, long seed, SimulationClock clock) {
    this.base = Objects.requireNonNull(base, "base must not be null");
    this.horizontalIntensity = requireIntensity("Horizontal", horizontalIntensity);
    this.verticalIntensity = requireIntensity("Vertical", verticalIntensity);
    if (!Double.isFinite(timeScale) || timeScale <= 0) {
      throw new IllegalArgumentException(
          "Time scale must be positive and finite but was " + timeScale);
    }
    this.timeScale = timeScale;
    this.seed = seed;
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.decay = Math.exp(-SAMPLE_INTERVAL / timeScale);
    this.noise = Math.sqrt(1 - decay * decay);
    restart();
  }

  /**
   * Returns the steady part of the wind.
   *
   * @return the base air velocity in m/s
   */
  public Vector3D getBase() {
    return base;
  }

  /**
   * Returns the standard deviation of the horizontal gusts.
   *
   * @return the intensity in m/s
   */
  public double getHorizontalIntensity() {
    return horizontalIntensity;
  }

  /**
   * Returns the standard deviation of the vertical gusts, away from the ground.
   *
   * @return the intensity in m/s
   */
  public double getVerticalIntensity() {
    return verticalIntensity;
  }

  /**
   * Returns how long a gust lasts.
   *
   * @return {@code tau} in seconds
   */
  public double getTimeScale() {
    return timeScale;
  }

  /**
   * Returns the seed of the random generator.
   *
   * @return the seed
   */
  public long getSeed() {
    return seed;
  }

  /**
   * Returns the air velocity at a position at the clock's current time: the base wind plus the
   * gust, with the vertical gust faded out near the ground.
   *
   * @param position the position in metres
   * @return the air velocity in m/s
   */
  @Override
  public Vector3D airVelocityAt(Vector3D position) {
    Vector3D gust = gustAt(clock.now());
    double fade = Math.clamp(position.z() / GROUND_BLEND_HEIGHT, 0.0, 1.0);
    return base.add(new Vector3D(gust.x(), gust.y(), gust.z() * fade));
  }

  /**
   * Returns the gust alone, before the ground fade, at a time. The same seed and time always
   * give the same gust.
   *
   * @param time the simulation time in seconds, finite and not negative
   * @return the gust velocity in m/s
   * @throws IllegalArgumentException if the time is negative or not finite
   */
  public Vector3D gustAt(double time) {
    if (!Double.isFinite(time) || time < 0) {
      throw new IllegalArgumentException(
          "Time must be finite and not negative but was " + time);
    }
    long target = sampleIndex(time);
    if (target < sample) {
      restart();
    }
    while (sample < target) {
      gustX = gustX * decay + horizontalIntensity * noise * random.nextGaussian();
      gustY = gustY * decay + horizontalIntensity * noise * random.nextGaussian();
      gustZ = gustZ * decay + verticalIntensity * noise * random.nextGaussian();
      sample++;
    }
    return new Vector3D(gustX, gustY, gustZ);
  }

  /**
   * Returns the number of the last gust sample at or before a time.
   *
   * @param time the simulation time in seconds, finite and not negative
   * @return the sample number, {@code floor(time / SAMPLE_INTERVAL)} with a small relative margin
   *     for rounding
   */
  static long sampleIndex(double time) {
    return (long) Math.floor(time / SAMPLE_INTERVAL * (1 + ROUNDING_MARGIN));
  }

  private void restart() {
    random = new Random(seed);
    sample = 0;
    gustX = horizontalIntensity * random.nextGaussian();
    gustY = horizontalIntensity * random.nextGaussian();
    gustZ = verticalIntensity * random.nextGaussian();
  }

  private static double requireIntensity(String name, double value) {
    if (!Double.isFinite(value) || value < 0) {
      throw new IllegalArgumentException(
          name + " gust intensity must be finite and not negative but was " + value);
    }
    return value;
  }
}
