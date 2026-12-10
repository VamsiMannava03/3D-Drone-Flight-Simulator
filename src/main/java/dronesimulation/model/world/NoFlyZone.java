package dronesimulation.model.world;

import dronesimulation.model.Vector3D;
import java.util.Objects;

/**
 * Airspace that drones must stay out of, such as the area around a hospital (FR14).
 *
 * <p>A zone is an upright cylinder: a circle on the ground, centred on ({@code centreX},
 * {@code centreY}), going straight up from the ground to {@code ceiling}. A drone is inside when
 * its centre is inside the cylinder or on its edge. There is no floor: every point below the
 * ceiling counts, which is fine since the ground stops drones at height 0.
 *
 * @param id a short name used in event details, such as {@code "hospital"}; not {@code null},
 *     blank or with a line break
 * @param centreX the x of the centre of the circle, in metres, finite
 * @param centreY the y of the centre of the circle, in metres, finite
 * @param radius the radius of the circle, in metres, positive and finite
 * @param ceiling the height of the top of the zone, in metres, positive and finite
 */
public record NoFlyZone(String id, double centreX, double centreY, double radius,
    double ceiling) {

  /**
   * Creates a zone and checks its values.
   *
   * @throws NullPointerException if the id is {@code null}
   * @throws IllegalArgumentException if the id is blank or has a line break, the centre is not
   *     finite, or the radius or ceiling is not positive and finite
   */
  public NoFlyZone {
    Objects.requireNonNull(id, "id must not be null");
    if (id.isBlank()) {
      throw new IllegalArgumentException("Zone id must not be blank");
    }
    // The id goes into event details, which must stay on one line
    if (id.indexOf('\n') >= 0 || id.indexOf('\r') >= 0) {
      throw new IllegalArgumentException("Zone id must not contain line breaks");
    }
    if (!Double.isFinite(centreX) || !Double.isFinite(centreY)) {
      throw new IllegalArgumentException(
          "Centre must be finite but was (" + centreX + ", " + centreY + ")");
    }
    requirePositive("Radius", radius);
    requirePositive("Ceiling", ceiling);
  }

  /**
   * Returns whether a point is inside the zone or on its edge.
   *
   * <p>Example: for a zone with centre (0, 0), radius 50 and ceiling 120, the point (30, 40, 100)
   * is inside, since it is exactly 50 m from the centre and below 120 m.
   *
   * @param point the point, not {@code null}
   * @return {@code true} if the point is inside or on the edge
   * @throws NullPointerException if the point is {@code null}
   */
  public boolean contains(Vector3D point) {
    Objects.requireNonNull(point, "point must not be null");
    double distance = Math.hypot(point.x() - centreX, point.y() - centreY);
    return distance <= radius && point.z() <= ceiling;
  }

  private static void requirePositive(String name, double value) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be positive and finite but was " + value);
    }
  }
}
