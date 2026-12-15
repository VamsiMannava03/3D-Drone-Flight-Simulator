package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.Payload;
import java.util.Objects;

/**
 * A read-only copy of one drone at one moment, for the views.
 *
 * @param id the drone's id
 * @param type the drone's kind, such as {@code Quadcopter}
 * @param state the name of its lifecycle state, such as {@code FLYING}, for showing only: views
 *     decide what to draw from {@code active} and {@code crashed}
 * @param active whether it is in the air and flying, as {@link Drone#isActive()}
 * @param crashed whether it has crashed, as {@link Drone#isCrashed()}
 * @param position where it is, in metres
 * @param velocity how fast it moves, in m/s
 * @param thrust the thrust force it makes, in newtons
 * @param throttle its throttle, from 0 to 1
 * @param batteryLevel its battery level, from 0 to 1
 * @param radius its size, in metres
 * @param mass its mass now, in kilograms, which changes when it picks up or drops a payload
 * @param home where it started, in metres
 * @param target where its controller is flying it, or {@code null} if it has no point target
 * @param missionStep the mission step it is flying, such as {@code "goto 10.0 5.0 15.0"}, or an
 *     empty string if it is not on a mission
 * @param maxThrust the most thrust it can make, in newtons; 0 if not known
 * @param batteryCapacity how much energy its battery holds when full, in watt-hours; 0 if not
 *     known
 * @param payload the mass of the payload it carries, in kilograms; 0 if it carries none
 */
public record DroneSnapshot(String id, String type, String state, boolean active,
    boolean crashed, Vector3D position, Vector3D velocity, Vector3D thrust, double throttle,
    double batteryLevel, double radius, double mass, Vector3D home, Vector3D target,
    String missionStep, double maxThrust, double batteryCapacity, double payload) {

  /**
   * Checks the mission step.
   *
   * @throws NullPointerException if the mission step is {@code null}
   */
  public DroneSnapshot {
    Objects.requireNonNull(missionStep, "missionStep must not be null");
  }

  /**
   * A snapshot of a drone that carries no payload.
   *
   * @param id the drone's id
   * @param type the drone's kind
   * @param state the name of its lifecycle state
   * @param active whether it is in the air and flying
   * @param crashed whether it has crashed
   * @param position where it is
   * @param velocity how fast it moves
   * @param thrust the thrust force it makes
   * @param throttle its throttle, from 0 to 1
   * @param batteryLevel its battery level, from 0 to 1
   * @param radius its size
   * @param mass its mass now
   * @param home where it started
   * @param target where its controller is flying it, or {@code null}
   * @param missionStep the mission step it is flying, or an empty string
   * @param maxThrust the most thrust it can make, in newtons; 0 if not known
   * @param batteryCapacity its battery's capacity, in watt-hours; 0 if not known
   */
  public DroneSnapshot(String id, String type, String state, boolean active, boolean crashed,
      Vector3D position, Vector3D velocity, Vector3D thrust, double throttle,
      double batteryLevel, double radius, double mass, Vector3D home, Vector3D target,
      String missionStep, double maxThrust, double batteryCapacity) {
    this(id, type, state, active, crashed, position, velocity, thrust, throttle, batteryLevel,
        radius, mass, home, target, missionStep, maxThrust, batteryCapacity, 0);
  }

  /**
   * A snapshot without the drone's specifications (max thrust and battery capacity are 0).
   *
   * @param id the drone's id
   * @param type the drone's kind
   * @param state the name of its lifecycle state
   * @param active whether it is in the air and flying
   * @param crashed whether it has crashed
   * @param position where it is
   * @param velocity how fast it moves
   * @param thrust the thrust force it makes
   * @param throttle its throttle, from 0 to 1
   * @param batteryLevel its battery level, from 0 to 1
   * @param radius its size
   * @param mass its mass now
   * @param home where it started
   * @param target where its controller is flying it, or {@code null}
   * @param missionStep the mission step it is flying, or an empty string
   */
  public DroneSnapshot(String id, String type, String state, boolean active, boolean crashed,
      Vector3D position, Vector3D velocity, Vector3D thrust, double throttle,
      double batteryLevel, double radius, double mass, Vector3D home, Vector3D target,
      String missionStep) {
    this(id, type, state, active, crashed, position, velocity, thrust, throttle, batteryLevel,
        radius, mass, home, target, missionStep, 0, 0, 0);
  }

  /**
   * Creates the snapshot of a drone that is not on a mission.
   *
   * @param id the drone's id
   * @param type the drone's kind
   * @param state the name of its lifecycle state
   * @param active whether it is in the air and flying
   * @param crashed whether it has crashed
   * @param position where it is
   * @param velocity how fast it moves
   * @param thrust the thrust force it makes
   * @param throttle its throttle, from 0 to 1
   * @param batteryLevel its battery level, from 0 to 1
   * @param radius its size
   * @param mass its mass now
   * @param home where it started
   * @param target where its controller is flying it, or {@code null}
   */
  public DroneSnapshot(String id, String type, String state, boolean active, boolean crashed,
      Vector3D position, Vector3D velocity, Vector3D thrust, double throttle,
      double batteryLevel, double radius, double mass, Vector3D home, Vector3D target) {
    this(id, type, state, active, crashed, position, velocity, thrust, throttle, batteryLevel,
        radius, mass, home, target, "");
  }

  /**
   * Copies a drone.
   *
   * @param drone the drone, not {@code null}
   * @param home where it started, not {@code null}
   * @param target where its controller is flying it, or {@code null}
   * @return its snapshot
   */
  public static DroneSnapshot of(Drone drone, Vector3D home, Vector3D target) {
    return of(drone, home, target, "");
  }

  /**
   * Copies a drone on a mission.
   *
   * @param drone the drone, not {@code null}
   * @param home where it started, not {@code null}
   * @param target where its controller is flying it, or {@code null}
   * @param missionStep the mission step it is flying, or an empty string
   * @return its snapshot
   */
  public static DroneSnapshot of(Drone drone, Vector3D home, Vector3D target,
      String missionStep) {
    return new DroneSnapshot(drone.getId(), drone.getClass().getSimpleName(),
        drone.getState().name(), drone.isActive(), drone.isCrashed(), drone.getPosition(),
        drone.getVelocity(), drone.getThrust(), drone.getThrottle(), drone.getBatteryLevel(),
        drone.getRadius(), drone.getMass(), home, target, missionStep, drone.getMaxThrust(),
        drone.getBatteryCapacity(), drone.getPayload().map(Payload::mass).orElse(0.0));
  }
}
