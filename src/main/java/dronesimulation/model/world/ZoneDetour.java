package dronesimulation.model.world;

import dronesimulation.model.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Plans a way round no-fly zones. A straight line from one point to another that would pass
 * through a zone, below its ceiling, is replaced by the shorter way round: a straight line to
 * the edge of a circle a margin outside the zone, along that circle, and a straight line off it
 * to the goal. Every straight line stays outside the zone by at least half the margin. The plan
 * is pure geometry, so the same points always give the same way round.
 */
public final class ZoneDetour {

  /** How far outside a zone's edge the way round goes, in m. */
  public static final double MARGIN = 6;
  /** How far above a zone's ceiling a drone may fly straight over it, in m. */
  public static final double OVER_THE_TOP = 3;
  /** The widest turn between two points on the way round, in radians. */
  public static final double MAX_TURN = Math.toRadians(30);
  /** How many zones one trip may go round, so zones next to each other cannot loop forever. */
  static final int MAX_ZONES = 8;

  private ZoneDetour() {
  }

  /**
   * Plans the way from one point to another round the zones in its way.
   *
   * @param from where the drone is
   * @param to where it should go
   * @param zones the no-fly zones
   * @return the points to fly through in order, ending with {@code to}; just {@code to} when the
   *     straight line is clear
   * @throws NullPointerException if any argument is {@code null}
   */
  public static List<Vector3D> route(Vector3D from, Vector3D to, List<NoFlyZone> zones) {
    Objects.requireNonNull(from, "from must not be null");
    Objects.requireNonNull(to, "to must not be null");
    Objects.requireNonNull(zones, "zones must not be null");
    List<Vector3D> path = new ArrayList<>(List.of(from, to));
    for (int round = 0; round < MAX_ZONES; round++) {
      boolean changed = false;
      for (int i = 0; i + 1 < path.size() && !changed; i++) {
        Optional<NoFlyZone> zone = firstCrossed(path.get(i), path.get(i + 1), zones);
        if (zone.isPresent()) {
          path.addAll(i + 1, round(path.get(i), path.get(i + 1), zone.get()));
          changed = true;
        }
      }
      if (!changed) {
        break;
      }
    }
    return List.copyOf(path.subList(1, path.size()));
  }

  /**
   * Returns the first zone the straight line from one point to another passes through, below
   * the ceiling, or within half the margin of its edge.
   *
   * @param from the start of the line
   * @param to the end of the line
   * @param zones the zones
   * @return the first zone in the list it crosses, if any
   */
  public static Optional<NoFlyZone> firstCrossed(Vector3D from, Vector3D to,
      List<NoFlyZone> zones) {
    return zones.stream().filter(z -> crosses(from, to, z)).findFirst();
  }

  /**
   * Tells whether the straight line from one point to another comes within half the margin of a
   * zone, low enough to be in it. A line that starts inside the zone is not counted: the drone is
   * already in it and the quickest way out is straight on.
   *
   * @param from the start of the line
   * @param to the end of the line
   * @param zone the zone
   * @return {@code true} if the line needs to go round the zone
   */
  public static boolean crosses(Vector3D from, Vector3D to, NoFlyZone zone) {
    if (Math.min(from.z(), to.z()) > zone.ceiling() + OVER_THE_TOP || zone.contains(from)) {
      return false;
    }
    // a line from or to a point near the edge counts only if it dips closer than that point,
    // so the last leg to a goal just outside the zone is not sent round again
    double fromDistance = Math.hypot(from.x() - zone.centreX(), from.y() - zone.centreY());
    double toDistance = Math.hypot(to.x() - zone.centreX(), to.y() - zone.centreY());
    double limit = Math.min(zone.radius() + MARGIN / 2,
        Math.min(fromDistance, toDistance) - 1e-6);
    return distanceToLine(zone.centreX(), zone.centreY(), from, to)
        < Math.max(zone.radius(), limit);
  }

  /**
   * Returns the zone a point is in, if any.
   *
   * @param point the point
   * @param zones the zones
   * @return the first zone that contains it
   */
  public static Optional<NoFlyZone> zoneAt(Vector3D point, List<NoFlyZone> zones) {
    Objects.requireNonNull(point, "point must not be null");
    return zones.stream().filter(z -> z.contains(point)).findFirst();
  }

  /** The points round one zone between two points, not counting either end point itself. */
  private static List<Vector3D> round(Vector3D from, Vector3D to, NoFlyZone zone) {
    double cx = zone.centreX();
    double cy = zone.centreY();
    double r = zone.radius() + MARGIN;
    double fromAngle = Math.atan2(from.y() - cy, from.x() - cx);
    double toAngle = Math.atan2(to.y() - cy, to.x() - cx);
    // where the straight lines from each end touch the circle
    double fromTouch = touch(Math.hypot(from.x() - cx, from.y() - cy), r);
    double toTouch = touch(Math.hypot(to.x() - cx, to.y() - cy), r);
    double leftStart = fromAngle + fromTouch;
    double leftArc = wrap(toAngle - toTouch - leftStart);
    double rightStart = fromAngle - fromTouch;
    double rightArc = wrap(rightStart - (toAngle + toTouch));
    boolean left = leftArc <= rightArc; // anticlockwise on a tie, so the plan is always the same
    double start = left ? leftStart : rightStart;
    double arc = left ? leftArc : rightArc;
    double direction = left ? 1 : -1;
    int turns = Math.max(1, (int) Math.ceil(arc / MAX_TURN));
    double turn = arc / turns;
    // the corners sit a little further out, so the straight lines between them stay on the circle
    double corner = r / Math.cos(turn / 2);
    List<Vector3D> points = new ArrayList<>();
    for (int k = 0; k <= turns; k++) {
      double angle = start + direction * k * turn;
      points.add(new Vector3D(cx + corner * Math.cos(angle), cy + corner * Math.sin(angle),
          to.z()));
    }
    return points;
  }

  /** The angle from a point's direction to where its line touches the circle; 0 when inside. */
  private static double touch(double distance, double radius) {
    return distance > radius ? Math.acos(radius / distance) : 0;
  }

  /** An angle brought into 0 (inclusive) to a full turn (exclusive). */
  private static double wrap(double angle) {
    double full = 2 * Math.PI;
    double wrapped = angle % full;
    return wrapped < 0 ? wrapped + full : wrapped;
  }

  /** The distance across the ground from a point to the straight line between two points. */
  static double distanceToLine(double px, double py, Vector3D a, Vector3D b) {
    double dx = b.x() - a.x();
    double dy = b.y() - a.y();
    double length2 = dx * dx + dy * dy;
    double t = length2 == 0 ? 0
        : Math.clamp(((px - a.x()) * dx + (py - a.y()) * dy) / length2, 0.0, 1.0);
    return Math.hypot(px - (a.x() + t * dx), py - (a.y() + t * dy));
  }
}
