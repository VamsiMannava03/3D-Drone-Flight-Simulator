package dronesimulation.view.panel;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.Compass;
import java.util.Locale;

/**
 * Words for the wind of a snapshot, for the views: how fast it blows and where it comes from.
 * Wind is named after where it comes from, so air moving east is a west wind.
 */
public final class WindLabel {

  /** Below this speed, in m/s, the air counts as calm. */
  public static final double CALM_SPEED = 0.05;

  private WindLabel() {
    // static helpers only
  }

  /**
   * Returns whether the air is calm: its speed across the ground is below {@link #CALM_SPEED}.
   *
   * @param wind the air velocity in m/s
   * @return true if there is no wind worth showing
   */
  public static boolean calm(Vector3D wind) {
    return Math.hypot(wind.x(), wind.y()) < CALM_SPEED;
  }

  /**
   * Returns the compass direction nearest to where the wind comes from.
   *
   * @param wind the air velocity in m/s, not calm
   * @return the direction it blows from, such as {@link Compass#WEST} for air moving east
   */
  public static Compass from(Vector3D wind) {
    Compass best = Compass.NORTH;
    double bestDot = Double.NEGATIVE_INFINITY;
    for (Compass c : Compass.values()) {
      // the wind comes from the side opposite to where it moves
      double dot = -(c.toward().x() * wind.x() + c.toward().y() * wind.y());
      if (dot > bestDot) {
        bestDot = dot;
        best = c;
      }
    }
    return best;
  }

  /**
   * Describes the wind, such as {@code "Wind 5.2 m/s from the west"}, or {@code "Calm"}.
   *
   * @param wind the air velocity in m/s
   * @return the text
   */
  public static String describe(Vector3D wind) {
    if (calm(wind)) {
      return "Calm";
    }
    return String.format(Locale.ROOT, "Wind %.1f m/s from the %s",
        Math.hypot(wind.x(), wind.y()),
        from(wind).name().toLowerCase(Locale.ROOT).replace('_', '-'));
  }
}
