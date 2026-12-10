package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.FixedWingController;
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

  /** A controller that keeps the drone at a point: a circle around it for a plane, else a hover. */
  static FlightController holdAt(Drone drone, Vector3D point) {
    return isPlane(drone)
        ? new FixedWingController(point, CIRCLE_RADIUS)
        : new HoverController(point);
  }
}
