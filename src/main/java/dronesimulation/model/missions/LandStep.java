package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;

/**
 * Descends straight down and completes once the drone has landed safely.
 *
 * <p>It aims a little below the ground, so the drone reaches it at a gentle speed instead of
 * slowing forever as it gets close. The controller's vertical speed limit keeps the touchdown
 * well under the 3 m/s crash speed.
 */
public final class LandStep implements MissionStep {

  /** How far below the ground the descent aims, in metres. */
  static final double AIM_BELOW_GROUND = 1.0;

  private FlightController controller = NullFlightController.INSTANCE;

  /** Creates the step. */
  public LandStep() {
    // no settings
  }

  @Override
  public boolean isValidFor(Drone drone) {
    return true;
  }

  /**
   * Starts the landing and aims below the drone's position.
   *
   * @throws IllegalStateException if the drone cannot land in its current state
   */
  @Override
  public void start(Drone drone) {
    drone.land();
    Vector3D p = drone.getPosition();
    controller = new HoverController(new Vector3D(p.x(), p.y(), -AIM_BELOW_GROUND));
  }

  @Override
  public void execute(Drone drone, double dt) {
    // the controller does the flying; ground contact finishes the landing
  }

  @Override
  public boolean isComplete(Drone drone) {
    return drone.isLanded();
  }

  @Override
  public MissionStep copy() {
    return new LandStep();
  }

  @Override
  public FlightController controller() {
    return controller;
  }
}
