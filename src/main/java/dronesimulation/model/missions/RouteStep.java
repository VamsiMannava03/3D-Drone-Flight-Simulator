package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Flies a multirotor through a list of points to its goal, such as the way round a no-fly zone:
 * it heads for each point in turn and moves on to the next as soon as it is close, without
 * stopping, then flies to the last point and holds it there. The step is complete once the drone
 * has arrived at the last point.
 */
public final class RouteStep implements MissionStep {

  /** How close a drone must come to a point on the way before it heads for the next, in m. */
  public static final double PASS_DISTANCE = 3;

  private final List<Vector3D> points;
  private final String around;
  private int next;
  private WaypointController leg;
  private final FlightController controller = new Follow();

  /**
   * Creates the step.
   *
   * @param points the points to fly through, ending with the goal; at least one, none below the
   *     ground
   * @param around what the way goes round, for people, such as {@code "hospital"}
   * @throws NullPointerException if the points, any point or the name is {@code null}
   * @throws IllegalArgumentException if there are no points or one is below the ground
   */
  public RouteStep(List<Vector3D> points, String around) {
    this.points = List.copyOf(points);
    this.around = Objects.requireNonNull(around, "around must not be null");
    if (this.points.isEmpty()) {
      throw new IllegalArgumentException("A route needs at least one point");
    }
    for (Vector3D point : this.points) {
      if (point.z() < 0) {
        throw new IllegalArgumentException("A route point must not be below the ground but was "
            + point);
      }
    }
  }

  /**
   * Returns the points it flies through.
   *
   * @return the points, ending with the goal
   */
  public List<Vector3D> getPoints() {
    return points;
  }

  /**
   * Returns the goal, the last point.
   *
   * @return where the drone ends up
   */
  public Vector3D getTarget() {
    return points.get(points.size() - 1);
  }

  /**
   * Returns what the way goes round.
   *
   * @return such as {@code "hospital"}
   */
  public String getAround() {
    return around;
  }

  /**
   * Tells which point the drone is heading for.
   *
   * @return its index in {@link #getPoints()}
   */
  public int getNext() {
    return next;
  }

  /**
   * Tells whether a drone can fly the route: a plane cannot, as it cannot pass close by points.
   *
   * @param drone the drone
   * @return {@code true} for a multirotor
   */
  @Override
  public boolean isValidFor(Drone drone) {
    return !Planes.isPlane(drone);
  }

  @Override
  public void start(Drone drone) {
    next = 0;
    leg = new WaypointController(points.get(0));
  }

  @Override
  public void execute(Drone drone, double dt) {
    // the controller does the flying, and moves on from point to point
  }

  @Override
  public boolean isComplete(Drone drone) {
    return leg != null && next == points.size() - 1 && leg.hasArrived(drone);
  }

  @Override
  public MissionStep copy() {
    return new RouteStep(points, around);
  }

  @Override
  public FlightController controller() {
    return controller;
  }

  /** Flies the current leg, and turns to the next point once the drone is close. */
  private final class Follow implements FlightController {

    @Override
    public ControlCommand decide(Drone drone, double dt) {
      if (leg == null) {
        start(drone);
      }
      while (next < points.size() - 1
          && points.get(next).subtract(drone.getPosition()).magnitude() < PASS_DISTANCE) {
        next++;
        leg = new WaypointController(points.get(next));
      }
      return leg.decide(drone, dt);
    }

    @Override
    public boolean hasArrived(Drone drone) {
      return isComplete(drone);
    }

    @Override
    public Optional<Vector3D> target() {
      return Optional.of(getTarget()); // the goal, not the corner on the way
    }

    @Override
    public void reset() {
      if (leg != null) {
        leg.reset();
      }
    }
  }
}
