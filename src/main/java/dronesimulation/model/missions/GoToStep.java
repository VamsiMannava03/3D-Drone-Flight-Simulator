package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FixedWingController;
import dronesimulation.model.control.FixedWingGains;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import java.util.Objects;

/**
 * Flies to a point and completes once the drone is there and has slowed down.
 *
 * <p>A fixed-wing drone flies to the point and circles it instead, and completes once it is on
 * the circle, about 50 m from the point; a payload dropped next is dropped there.
 */
public final class GoToStep implements MissionStep {

  private final Vector3D target;
  private FlightController controller = NullFlightController.INSTANCE;
  private FlightController waypoint;

  /**
   * Creates the step.
   *
   * @param target the point to fly to, in metres, not {@code null} and not below the ground
   * @throws NullPointerException if the target is {@code null}
   * @throws IllegalArgumentException if the target is below the ground
   */
  public GoToStep(Vector3D target) {
    Objects.requireNonNull(target, "target must not be null");
    if (target.z() < 0) {
      throw new IllegalArgumentException("Target must not be below the ground but was " + target);
    }
    this.target = target;
  }

  /**
   * Returns the point to fly to.
   *
   * @return the target in metres
   */
  public Vector3D getTarget() {
    return target;
  }

  @Override
  public boolean isValidFor(Drone drone) {
    return true;
  }

  /** Starts a fresh controller, so the step can be flown again with the same result. */
  @Override
  public void start(Drone drone) {
    start(drone, AirData.CALM);
  }

  /** Starts a fresh controller; a plane's gets the air, so it knows the wind. */
  @Override
  public void start(Drone drone, AirData air) {
    waypoint = Planes.isPlane(drone)
        ? new FixedWingController(target, Planes.circleRadius(target, air),
            FixedWingGains.DEFAULT, air)
        : new WaypointController(target);
    controller = waypoint;
  }

  @Override
  public void execute(Drone drone, double dt) {
    // the controller does the flying
  }

  @Override
  public boolean isComplete(Drone drone) {
    return waypoint != null && waypoint.hasArrived(drone);
  }

  @Override
  public MissionStep copy() {
    return new GoToStep(target);
  }

  @Override
  public FlightController controller() {
    return controller;
  }
}
