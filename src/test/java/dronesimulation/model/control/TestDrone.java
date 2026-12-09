package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneState;
import dronesimulation.model.drones.NullDroneState;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.physics.DragArea;
import java.util.Optional;

/**
 * A minimal flying drone for controller tests: active unless parked, pushes with
 * {@code direction * throttle * maxThrust} and counts every call that changes it.
 */
final class TestDrone implements Drone {

  static final double MASS = 1.5;
  static final double MAX_THRUST = 30;
  static final DragArea DRAG_AREA = new DragArea(0.02, 0.05);

  private final double mass;
  private final double maxThrust;
  private Vector3D position;
  private Vector3D velocity;
  private double throttle;
  private Vector3D thrustDirection = Vector3D.UP;
  private int changes;
  private boolean active = true;

  TestDrone(Vector3D position) {
    this(MASS, MAX_THRUST, position, Vector3D.ZERO);
  }

  TestDrone(Vector3D position, Vector3D velocity) {
    this(MASS, MAX_THRUST, position, velocity);
  }

  TestDrone(double mass, double maxThrust, Vector3D position, Vector3D velocity) {
    this.mass = mass;
    this.maxThrust = maxThrust;
    this.position = position;
    this.velocity = velocity;
  }

  /** Puts the drone somewhere else without counting it as a change by the code under test. */
  void teleport(Vector3D newPosition, Vector3D newVelocity) {
    position = newPosition;
    velocity = newVelocity;
  }

  /** Parks or wakes the drone, like a lifecycle change, without counting it as a change. */
  void setActive(boolean active) {
    this.active = active;
  }

  int changes() {
    return changes;
  }

  @Override
  public String getId() {
    return "test";
  }

  @Override
  public DroneState getState() {
    return NullDroneState.INSTANCE;
  }

  @Override
  public double getBatteryLevel() {
    return 1;
  }

  @Override
  public double getMaxThrust() {
    return maxThrust;
  }

  @Override
  public double getRadius() {
    return 0.3;
  }

  @Override
  public double getThrottle() {
    return throttle;
  }

  @Override
  public void setThrottle(double throttle) {
    changes++;
    this.throttle = throttle;
  }

  @Override
  public Vector3D getThrustDirection() {
    return thrustDirection;
  }

  @Override
  public void setThrustDirection(Vector3D direction) {
    changes++;
    thrustDirection = direction.normalize();
  }

  @Override
  public void update(double dt) {
    changes++;
  }

  @Override
  public void onGroundContact(double verticalSpeed) {
    changes++;
  }

  @Override
  public void takeOff() {
    changes++;
  }

  // No @Override: open PR #25 adds this method to Drone, and this class must compile either way
  public void climbComplete() {
    changes++;
  }

  @Override
  public void land() {
    changes++;
  }

  @Override
  public void crash() {
    changes++;
  }

  @Override
  public Vector3D getPosition() {
    return position;
  }

  @Override
  public void setPosition(Vector3D position) {
    changes++;
    this.position = position;
  }

  @Override
  public Vector3D getVelocity() {
    return velocity;
  }

  @Override
  public void setVelocity(Vector3D velocity) {
    changes++;
    this.velocity = velocity;
  }

  @Override
  public double getMass() {
    return mass;
  }

  @Override
  public DragArea getDragArea() {
    return DRAG_AREA;
  }

  @Override
  public Vector3D ownForces() {
    return thrustDirection.scale(throttle * maxThrust);
  }

  @Override
  public boolean isActive() {
    return active;
  }

  @Override
  public Optional<Payload> getPayload() {
    return Optional.empty();
  }

  @Override
  public void attachPayload(Payload payload) {
    // not needed by controller tests
  }

  @Override
  public void releasePayload() {
    // not needed by controller tests
  }
}
