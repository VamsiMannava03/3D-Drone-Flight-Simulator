package dronesimulation.controller;

import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.GustyWind;
import dronesimulation.model.physics.SimulationClock;
import java.util.Locale;
import java.util.Objects;

/**
 * The wind a run is set up with, as a user gives it: a steady speed, the direction it comes from,
 * and how gusty it is, such as "5 m/s from the west with light gusts". It is immutable: each
 * change gives a new setting.
 *
 * @param speed the steady wind speed, in m/s, from 0 to {@link #MAX_SPEED}
 * @param from the direction the wind comes from, as a weather report names it: a west wind
 *     blows toward the east
 * @param gusts how strong the random gusts on top of the steady wind are
 */
public record Wind(double speed, Compass from, Gusts gusts) {

  /** The strongest steady wind a run can be given, in m/s. */
  public static final double MAX_SPEED = 12;

  /** Still air: no steady wind and no gusts, so the seed changes nothing. */
  public static final Wind CALM = new Wind(0, Compass.WEST, Gusts.NONE);

  /** How long a gust lasts before it fades, in seconds (the gusts' correlation time). */
  private static final double GUST_TIME = 2;

  /**
   * How strong the random gusts are: the standard deviation of the gust speed, sideways and up
   * or down. The gusts come from the run's seeded generator, so the same seed gives the same
   * gusts.
   */
  public enum Gusts {
    /** No gusts: the wind is steady. */
    NONE("none", 0, 0),
    /** Light gusts, about 0.75 m/s sideways. */
    LIGHT("light", 0.75, 0.25),
    /** Moderate gusts, about 1.5 m/s sideways. */
    MODERATE("moderate", 1.5, 0.5),
    /** Strong gusts, about 3 m/s sideways. */
    STRONG("strong", 3, 1);

    private final String label;
    private final double horizontal;
    private final double vertical;

    Gusts(String label, double horizontal, double vertical) {
      this.label = label;
      this.horizontal = horizontal;
      this.vertical = vertical;
    }

    /**
     * Returns the name people use, such as {@code "light"}.
     *
     * @return the name
     */
    public String label() {
      return label;
    }

    /**
     * Returns the standard deviation of the sideways gusts.
     *
     * @return the gust strength along x and y, in m/s
     */
    public double horizontal() {
      return horizontal;
    }

    /**
     * Returns the standard deviation of the up and down gusts.
     *
     * @return the gust strength along z, in m/s
     */
    public double vertical() {
      return vertical;
    }

    /**
     * Finds a gust level by its name, ignoring case.
     *
     * @param label a name such as {@code "light"}
     * @return the level
     * @throws IllegalArgumentException if no level has that name
     */
    public static Gusts named(String label) {
      for (Gusts gusts : values()) {
        if (gusts.label.equalsIgnoreCase(label)) {
          return gusts;
        }
      }
      throw new IllegalArgumentException("No gusts called " + label
          + ": use none, light, moderate or strong");
    }
  }

  /**
   * Checks the setting.
   *
   * @throws NullPointerException if the direction or the gusts are {@code null}
   * @throws IllegalArgumentException if the speed is not from 0 to {@link #MAX_SPEED}
   */
  public Wind {
    Objects.requireNonNull(from, "from must not be null");
    Objects.requireNonNull(gusts, "gusts must not be null");
    if (!(speed >= 0 && speed <= MAX_SPEED)) {
      throw new IllegalArgumentException(
          "Wind must be from 0 to " + (int) MAX_SPEED + " m/s but was " + speed);
    }
  }

  /**
   * Returns this wind at another speed.
   *
   * @param newSpeed the steady speed, in m/s, from 0 to {@link #MAX_SPEED}
   * @return the new setting
   * @throws IllegalArgumentException if the speed is out of range
   */
  public Wind withSpeed(double newSpeed) {
    return new Wind(newSpeed, from, gusts);
  }

  /**
   * Returns this wind from another direction.
   *
   * @param newFrom where it comes from, not {@code null}
   * @return the new setting
   */
  public Wind withFrom(Compass newFrom) {
    return new Wind(speed, newFrom, gusts);
  }

  /**
   * Returns this wind with other gusts.
   *
   * @param newGusts how gusty, not {@code null}
   * @return the new setting
   */
  public Wind withGusts(Gusts newGusts) {
    return new Wind(speed, from, newGusts);
  }

  /**
   * Tells whether the seed changes anything: only gusts are random.
   *
   * @return {@code true} if the wind has gusts
   */
  public boolean gusty() {
    return gusts != Gusts.NONE;
  }

  /**
   * Builds the air's movement for a run: the steady wind from its direction, with seeded gusts.
   *
   * @param seed the gusts' seed
   * @param clock the engine's clock, for the gusts
   * @return the wind field
   */
  public GustyWind field(long seed, SimulationClock clock) {
    return new GustyWind(ConstantWind.from(from, speed).velocity(), gusts.horizontal(),
        gusts.vertical(), GUST_TIME, seed, clock);
  }

  /**
   * Describes the wind for people, such as {@code "5.0 m/s from the west, light gusts"}.
   *
   * @return the description
   */
  public String describe() {
    if (speed == 0) {
      return gusty() ? "no steady wind, " + gusts.label() + " gusts" : "calm";
    }
    return String.format(Locale.ROOT, "%.1f m/s from the %s, %s gusts", speed,
        directionName(from), gusts.label());
  }

  /**
   * Names a direction for people, such as {@code "north-west"}.
   *
   * @param direction the direction
   * @return its name in lower case
   */
  public static String directionName(Compass direction) {
    return direction.name().toLowerCase(Locale.ROOT).replace('_', '-');
  }

  /**
   * Finds a direction by its name, such as {@code "west"} or {@code "north-west"}, ignoring case.
   *
   * @param name the name
   * @return the direction
   * @throws IllegalArgumentException if no direction has that name
   */
  public static Compass direction(String name) {
    for (Compass direction : Compass.values()) {
      if (directionName(direction).equalsIgnoreCase(name.replace('_', '-'))) {
        return direction;
      }
    }
    throw new IllegalArgumentException("No direction called " + name
        + ": use north, north-east, east, south-east, south, south-west, west or north-west");
  }
}
