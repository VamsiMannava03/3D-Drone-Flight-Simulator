package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;

/**
 * A read-only copy of one drone at one moment, for the views.
 *
 * @param id the drone's id
 * @param state the name of its lifecycle state, such as {@code FLYING}
 * @param position where it is, in metres
 * @param velocity how fast it moves, in m/s
 * @param throttle its throttle, from 0 to 1
 * @param batteryLevel its battery level, from 0 to 1
 * @param radius its size, in metres
 * @param mass its mass now, in kilograms, which changes when it picks up or drops a payload
 */
public record DroneSnapshot(String id, String state, Vector3D position, Vector3D velocity,
    double throttle, double batteryLevel, double radius, double mass) {

  /**
   * Copies a drone.
   *
   * @param drone the drone, not {@code null}
   * @return its snapshot
   */
  public static DroneSnapshot of(Drone drone) {
    return new DroneSnapshot(drone.getId(), drone.getState().name(), drone.getPosition(),
        drone.getVelocity(), drone.getThrottle(), drone.getBatteryLevel(), drone.getRadius(),
        drone.getMass());
  }
}
