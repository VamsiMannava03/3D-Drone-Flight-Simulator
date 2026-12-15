package dronesimulation.view.panel;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import java.util.Locale;

/**
 * What the wind does to one drone, read from its snapshot: how strong the wind is where it flies
 * and where it comes from, whether it blows against, behind or across its way, and how far the
 * drone leans to hold its course. The controller cancels the drift, so the path stays straight;
 * this makes the fight with the wind visible.
 */
public final class WindEffect {

  /** Below this wind speed the air is called calm, in m/s. */
  public static final double CALM = 0.3;
  /** Below this ground speed a drone is holding still rather than flying somewhere, in m/s. */
  public static final double MOVING = 1;

  /** How the wind meets a drone's way. */
  public enum Relation {
    /** Calm air, or a drone holding still. */
    NONE(""),
    /** The wind blows against the way it flies. */
    HEADWIND("headwind"),
    /** The wind blows the way it flies. */
    TAILWIND("tailwind"),
    /** The wind blows across its way. */
    CROSSWIND("crosswind");

    private final String text;

    Relation(String text) {
      this.text = text;
    }

    /**
     * Returns the relation in words.
     *
     * @return such as {@code "headwind"}, or an empty string for none
     */
    public String text() {
      return text;
    }
  }

  private WindEffect() {
  }

  /**
   * Returns the speed of the wind across the ground where the drone is.
   *
   * @param d the drone's snapshot
   * @return the horizontal wind speed, in m/s
   */
  public static double speed(DroneSnapshot d) {
    return Math.hypot(d.wind().x(), d.wind().y());
  }

  /**
   * Tells how the wind meets the drone's way: against it, behind it or across it.
   *
   * @param d the drone's snapshot
   * @return the relation; {@link Relation#NONE} in calm air or when it holds still
   */
  public static Relation relation(DroneSnapshot d) {
    Vector3D v = d.velocity();
    double ground = Math.hypot(v.x(), v.y());
    double wind = speed(d);
    if (wind < CALM || ground < MOVING) {
      return Relation.NONE;
    }
    double cos = (v.x() * d.wind().x() + v.y() * d.wind().y()) / (ground * wind);
    if (cos < -0.5) {
      return Relation.HEADWIND;
    }
    return cos > 0.5 ? Relation.TAILWIND : Relation.CROSSWIND;
  }

  /**
   * Returns how far a multirotor leans from upright, from the way its thrust points.
   *
   * @param d the drone's snapshot
   * @return the lean in degrees; 0 for a plane, a crashed drone or one making no thrust
   */
  public static double lean(DroneSnapshot d) {
    Vector3D t = d.thrust();
    if (d.crashed() || d.type().startsWith("FixedWing") || t.magnitude() < 0.1) {
      return 0;
    }
    return Math.toDegrees(Math.atan2(Math.hypot(t.x(), t.y()), t.z()));
  }

  /**
   * Returns the line its card shows, such as
   * {@code "wind 8.0 m/s from W · headwind · leans 14°"}.
   *
   * @param d the drone's snapshot
   * @return the line; {@code "calm air"} when there is no wind to speak of
   */
  public static String line(DroneSnapshot d) {
    double wind = speed(d);
    if (wind < CALM) {
      return "calm air";
    }
    StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "wind %.1f m/s from %s",
        wind, compassOf(d.wind())));
    Relation relation = relation(d);
    if (relation != Relation.NONE) {
      text.append("  ·  ").append(relation.text());
    }
    if (d.active() && !d.type().startsWith("FixedWing")) {
      text.append(String.format(Locale.ROOT, "  ·  leans %.0f°", lean(d)));
    }
    return text.toString();
  }

  /** The point the wind comes from, short, such as {@code "NW"}. */
  private static String compassOf(Vector3D wind) {
    StringBuilder letters = new StringBuilder();
    for (String part : WindLabel.from(wind).name().split("_")) {
      letters.append(part.charAt(0));
    }
    return letters.toString();
  }
}
