package dronesimulation.model.drones;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Wing;
import java.util.Objects;

/**
 * A fixed-wing drone: a propeller pushes it along its nose, and its wing gives lift once it moves
 * through the air (added by {@link dronesimulation.model.physics.LiftForce}, not here).
 *
 * <p>Its motor cannot lift it straight up, so it takes off by catapult: {@link #takeOff()} throws
 * it forward at {@link #LAUNCH_SPEED} along its heading, the level part of its nose. A new one
 * points its nose east (+x). It cannot hover, so missions fly it on circles instead.
 */
public final class FixedWing extends AbstractDrone {

  /** The speed the catapult gives it, in metres per second. */
  public static final double LAUNCH_SPEED = 15;

  private static final Vector3D EAST = new Vector3D(1, 0, 0);

  private final Wing wing;

  /**
   * Creates an idle fixed-wing drone at rest, its nose pointing east.
   *
   * @param id the unique id, not blank
   * @param mass the mass without payload in kilograms, positive and finite
   * @param maxThrust the maximum thrust in newtons, positive and finite
   * @param radius the collision radius in metres, positive and finite
   * @param dragArea how much the drone resists the air, not {@code null}
   * @param wing the wing, not {@code null} and not {@link Wing#NONE}
   * @param battery the drone's own battery, not {@code null} and not shared with another drone
   * @param position the starting position in metres, not {@code null}
   * @throws NullPointerException if any object argument is {@code null}
   * @throws IllegalArgumentException if the wing gives no lift, the id is blank or has a line
   *     break, or a number is out of range
   */
  public FixedWing(String id, double mass, double maxThrust, double radius, DragArea dragArea,
      Wing wing, Battery battery, Vector3D position) {
    super(id, mass, maxThrust, radius, dragArea, battery, position);
    this.wing = Objects.requireNonNull(wing, "wing must not be null");
    if (!wing.hasLift()) {
      throw new IllegalArgumentException("A fixed-wing drone needs a wing that gives lift");
    }
    setThrustDirection(EAST);
  }

  /**
   * Returns its wing.
   *
   * @return the wing, never {@link Wing#NONE}
   */
  @Override
  public Wing getWing() {
    return wing;
  }

  /**
   * Returns the direction its nose points in: the way its propeller pushes.
   *
   * @return the thrust direction
   */
  @Override
  public Vector3D getNoseDirection() {
    return getThrustDirection();
  }

  /**
   * Launches it by catapult: it starts taking off, moving at {@link #LAUNCH_SPEED} along its
   * heading. A nose pointing straight up or down launches it east.
   *
   * @throws IllegalStateException if it cannot take off in its current state
   */
  @Override
  public void takeOff() {
    super.takeOff();
    Vector3D nose = getThrustDirection();
    Vector3D heading = new Vector3D(nose.x(), nose.y(), 0);
    heading = heading.magnitude() == 0 ? EAST : heading.normalize();
    setThrustDirection(heading);
    setVelocity(heading.scale(LAUNCH_SPEED));
  }

  /** Does nothing: the catapult launches it, so it needs no thrust to beat its weight. */
  @Override
  protected void checkCanTakeOff() {
    // launched, not lifted
  }
}
