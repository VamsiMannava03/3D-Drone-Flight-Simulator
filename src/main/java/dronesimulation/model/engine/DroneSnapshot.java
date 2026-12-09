package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;

/**
 * A read-only copy of one drone at one moment, for the views.
 *
 * @param id the drone's id
 * @param type the drone's kind, such as {@code Quadcopter}
 * @param state the name of its lifecycle state, such as {@code FLYING}
 * @param position where it is, in metres
 * @param velocity how fast it moves, in m/s
 * @param thrust the thrust force it makes, in newtons
 * @param throttle its throttle, from 0 to 1
 * @param batteryLevel its battery level, from 0 to 1
 * @param radius its size, in metres
 * @param mass its mass now, in kilograms, which changes when it picks up or drops a payload
 * @param home where it started, in metres
 * @param target where its controller is flying it, or {@code null} if it has no point target
 */
public record DroneSnapshot(String id, String type, String state, Vector3D position,
    Vector3D velocity, Vector3D thrust, double throttle, double batteryLevel, double radius,
    double mass, Vector3D home, Vector3D target) {

  /**
   * Copies a drone.
   *
   * @param drone the drone, not {@code null}
   * @param home where it started, not {@code null}
   * @param target where its controller is flying it, or {@code null}
   * @return its snapshot
   */
  public static DroneSnapshot of(Drone drone, Vector3D home, Vector3D target) {
    Vector3D thrust = drone.getThrustDirection().scale(drone.getThrottle() * drone.getMaxThrust());
    return new DroneSnapshot(drone.getId(), drone.getClass().getSimpleName(),
        drone.getState().name(), drone.getPosition(), drone.getVelocity(), thrust,
        drone.getThrottle(), drone.getBatteryLevel(), drone.getRadius(), drone.getMass(), home,
        target);
  }
}
