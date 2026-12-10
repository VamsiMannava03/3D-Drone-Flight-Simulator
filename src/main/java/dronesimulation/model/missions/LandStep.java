package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FixedWingGains;
import dronesimulation.model.control.FixedWingLandingController;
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
 *
 * <p>A fixed-wing drone glides in instead. It touches down
 * {@link FixedWingLandingController#APPROACH_DISTANCE} metres ahead, in the direction it is flying,
 * which works best into the wind. It does not look at the wind or at obstacles: pick where the
 * step starts so that way is clear.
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
    start(drone, AirData.CALM);
  }

  /**
   * Starts this step knowing the air: a plane's controller gets it, so it knows the wind.
   *
   * @param drone the drone to act on, not {@code null}
   * @param air the atmosphere and wind the drone flies in, not {@code null}
   * @throws IllegalStateException if the drone cannot land in its current state
   */
  @Override
  public void start(Drone drone, AirData air) {
    drone.land();
    Vector3D p = drone.getPosition();
    if (Planes.isPlane(drone)) {
      Vector3D v = drone.getVelocity();
      Vector3D heading = new Vector3D(v.x(), v.y(), 0);
      if (heading.magnitude() == 0) {
        Vector3D nose = drone.getNoseDirection();
        heading = new Vector3D(nose.x(), nose.y(), 0);
      }
      heading = heading.magnitude() == 0 ? new Vector3D(1, 0, 0) : heading.normalize();
      Vector3D touchdown = p.add(heading.scale(FixedWingLandingController.APPROACH_DISTANCE));
      controller =
          new FixedWingLandingController(touchdown, heading, FixedWingGains.DEFAULT, air);
    } else {
      controller = new HoverController(new Vector3D(p.x(), p.y(), -AIM_BELOW_GROUND));
    }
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
