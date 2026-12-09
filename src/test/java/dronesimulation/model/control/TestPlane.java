package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.AbstractDrone;
import dronesimulation.model.drones.Battery;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Wing;

/**
 * A 2 kg fixed-wing test drone: a 0.30 m² wing of aspect ratio 6 that stalls at 14 degrees, a 12 N
 * motor and a small fuselage: 0.012 m² of drag area seen from the front, 0.02 m² from above. Its
 * nose is its thrust direction. It stands in for the real fixed-wing drone type until that exists.
 */
final class TestPlane extends AbstractDrone {

  static final Wing WING = new Wing(0.30, 6, Math.toRadians(14), 0.8);
  static final double MASS = 2;
  static final double MAX_THRUST = 12;

  private boolean launching;

  TestPlane(Vector3D position) {
    this(position, new Battery(50, 200));
  }

  TestPlane(Vector3D position, Battery battery) {
    super("plane", MASS, MAX_THRUST, 0.67, new DragArea(0.012, 0.02), battery, position);
  }

  @Override
  public Wing getWing() {
    return WING;
  }

  @Override
  public Vector3D getNoseDirection() {
    return getThrustDirection();
  }

  /**
   * Weighs nothing while it is being launched. {@link AbstractDrone#takeOff()} refuses a drone
   * heavier than its thrust, but a plane is thrown by a launcher and flies on its wing, so the
   * check must not see its weight. The real fixed-wing drone type should override take-off
   * instead.
   */
  @Override
  public double getMass() {
    return launching ? 0 : super.getMass();
  }

  /**
   * Launches the plane: it takes off and leaves the launcher at a velocity, nose first.
   *
   * @param velocity the launch velocity, not zero
   */
  void launch(Vector3D velocity) {
    launching = true;
    try {
      takeOff();
    } finally {
      launching = false;
    }
    setVelocity(velocity);
    setThrustDirection(velocity);
  }

  /**
   * Puts the plane in the air, already flying, at a position and velocity.
   *
   * @param position where it is
   * @param velocity how it moves, not zero
   * @return this plane
   */
  TestPlane flying(Vector3D position, Vector3D velocity) {
    setPosition(position);
    launch(velocity);
    climbComplete();
    return this;
  }
}
