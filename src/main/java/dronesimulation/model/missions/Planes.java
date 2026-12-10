package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FixedWingController;
import dronesimulation.model.control.FixedWingGains;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.drones.Drone;

/** How the steps fly a drone with a wing, which cannot stop in the air. */
final class Planes {

  /** The radius of the circle a plane flies around a point, in metres: room for a 5 m/s wind. */
  static final double CIRCLE_RADIUS = 50;

  private Planes() {
  }

  /** Whether the drone has a wing, so it must keep moving to stay up. */
  static boolean isPlane(Drone drone) {
    return drone.getWing().hasLift();
  }

  /**
   * A controller that keeps the drone at a point: a hover, or for a plane a circle around it, at
   * least as high as the launch height so a plane held just after launch does not skim the ground.
   */
  static FlightController holdAt(Drone drone, Vector3D point, AirData air) {
    if (!isPlane(drone)) {
      return new HoverController(point);
    }
    double height = Math.max(point.z(), FixedWingGains.DEFAULT.launchHeight());
    return new FixedWingController(new Vector3D(point.x(), point.y(), height), CIRCLE_RADIUS,
        FixedWingGains.DEFAULT, air);
  }

  /**
   * Turns a plane on the ground into the wind, as a catapult is set up, so it leaves it with
   * more airspeed, not less: launched with the wind behind it, it can sink back onto the ground.
   * In calm air, or with only a vertical wind, it keeps its heading.
   */
  static void faceIntoTheWind(Drone drone, AirData air) {
    Vector3D wind = air.wind().airVelocityAt(drone.getPosition());
    Vector3D level = new Vector3D(-wind.x(), -wind.y(), 0);
    if (level.magnitude() > 0) {
      drone.setThrustDirection(level);
    }
  }

  /**
   * Whether a plane's launch has failed: it is still taking off but back on the ground and nearly
   * stopped, for example after a launch with the wind behind it.
   */
  static boolean launchFailed(Drone drone) {
    return isPlane(drone) && drone.isTakingOff() && drone.getPosition().z() <= 0
        && drone.getVelocity().magnitude() < 1;
  }
}
