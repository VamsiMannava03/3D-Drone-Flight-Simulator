package dronesimulation.model.drones;

import dronesimulation.model.Vector3D;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.physics.PhysicsBody;
import java.util.Objects;
import java.util.Optional;

/**
 * A drone in the simulation.
 *
 * <p>A drone is a {@link PhysicsBody}, so the physics engine moves it. Its thrust is returned from
 * {@link #ownForces()} as thrust direction times throttle times maximum thrust, and is zero when
 * the battery is empty. {@link #isActive()} is {@code false} while the drone is idle, landed or
 * crashed. Flight controllers set the throttle and thrust direction, and the simulation calls
 * {@link #update(double)} every step. Missions are run by a separate mission runner, not by the
 * drone.
 */
public interface Drone extends PhysicsBody {

  /**
   * Returns the unique id of this drone.
   *
   * @return the id, never {@code null}
   */
  String getId();

  /**
   * Returns the current lifecycle state.
   *
   * @return the state, never {@code null}
   */
  DroneState getState();

  /**
   * Returns the remaining battery as a fraction.
   *
   * @return a value from 0.0 (empty) to 1.0 (full)
   */
  double getBatteryLevel();

  /**
   * Returns how much energy the battery holds when full.
   *
   * @return the capacity in watt-hours
   */
  double getBatteryCapacity();

  /**
   * Returns the maximum thrust the drone can produce.
   *
   * @return the thrust in newtons
   */
  double getMaxThrust();

  /**
   * Returns the radius used to check this drone for collisions, treating it as a sphere.
   *
   * @return the radius in metres, not negative
   */
  double getRadius();

  /**
   * Returns the current throttle.
   *
   * @return a value from 0.0 (off) to 1.0 (full)
   */
  double getThrottle();

  /**
   * Sets the throttle.
   *
   * @param throttle a value from 0.0 (off) to 1.0 (full)
   * @throws IllegalArgumentException if the throttle is outside 0.0 to 1.0
   */
  void setThrottle(double throttle);

  /**
   * Returns the direction the drone pushes in.
   *
   * @return a unit vector, {@link Vector3D#UP} by default
   */
  Vector3D getThrustDirection();

  /**
   * Sets the direction the drone pushes in. Tilting it sideways makes the drone move sideways.
   *
   * @param direction the direction, not {@code null} and not the zero vector; it is normalized
   * @throws NullPointerException if the direction is {@code null}
   * @throws IllegalArgumentException if the direction is the zero vector
   */
  void setThrustDirection(Vector3D direction);

  /**
   * Advances the drone by one simulation step, draining its battery.
   *
   * @param dt the time step in seconds, must be positive and finite
   * @throws IllegalArgumentException if {@code dt} is not positive and finite
   */
  void update(double dt);

  /**
   * Reports that the drone reached the ground. Above 3 m/s the drone crashes while taking off,
   * flying or landing. At or below 3 m/s it lands while flying or landing, and nothing happens
   * while taking off, as at lift-off. In other states contact is ignored.
   *
   * @param verticalSpeed the downward speed at touchdown in m/s, not negative and finite
   * @throws IllegalArgumentException if the speed is negative or not finite
   */
  void onGroundContact(double verticalSpeed);

  /**
   * Starts a take-off.
   *
   * @throws IllegalStateException if the drone cannot take off in its current state, its battery
   *     is empty, or it is too heavy for its thrust to lift
   */
  void takeOff();

  /**
   * Finishes a take-off once the drone has reached its target altitude.
   *
   * @throws IllegalStateException if the drone is not taking off
   */
  void climbComplete();

  /**
   * Starts a landing.
   *
   * @throws IllegalStateException if the drone cannot land in its current state
   */
  void land();

  /**
   * Marks the drone as crashed.
   *
   * @throws IllegalStateException if the drone cannot crash in its current state
   */
  void crash();

  /**
   * Returns whether the drone is taking off.
   *
   * @return {@code true} only in the taking-off state; {@code false} by default
   */
  default boolean isTakingOff() {
    return false;
  }

  /**
   * Returns whether the drone is in normal flight: done taking off and not landing.
   *
   * @return {@code true} only in the flying state; {@code false} by default
   */
  default boolean isFlying() {
    return false;
  }

  /**
   * Returns whether the drone has landed safely. A crashed drone has not landed.
   *
   * @return {@code true} only in the landed state; {@code false} by default
   */
  default boolean isLanded() {
    return false;
  }

  /**
   * Returns whether the drone has crashed.
   *
   * @return {@code true} only in the crashed state; {@code false} by default
   */
  default boolean isCrashed() {
    return false;
  }

  /**
   * Returns the payload the drone is carrying.
   *
   * @return the payload, or empty if it carries none; empty by default
   */
  default Optional<Payload> getPayload() {
    return Optional.empty();
  }

  /**
   * Attaches a payload. Its mass is added to the drone's mass at once.
   *
   * @param payload the payload, not {@code null}
   * @throws NullPointerException if the payload is {@code null}
   * @throws IllegalStateException if the drone already carries one or is not idle or landed
   * @throws UnsupportedOperationException by default, for drones that cannot carry payloads
   */
  default void attachPayload(Payload payload) {
    throw new UnsupportedOperationException("This drone cannot carry a payload");
  }

  /**
   * Releases the payload. Its mass is removed from the drone's mass at once.
   *
   * @throws IllegalStateException if the drone carries none or has crashed
   * @throws UnsupportedOperationException by default, for drones that cannot carry payloads
   */
  default void releasePayload() {
    throw new UnsupportedOperationException("This drone cannot carry a payload");
  }

  /**
   * Sets where the drone reports its events, such as take-off, landing and low battery.
   *
   * @param events where to report events, not {@code null}; by default the drone reports nothing
   * @throws NullPointerException if events is {@code null}
   */
  default void setEvents(EventPublisher events) {
    Objects.requireNonNull(events, "events must not be null");
  }

  /**
   * Returns the drone's thrust: thrust direction times throttle times maximum thrust.
   *
   * @return the thrust in newtons, {@link Vector3D#ZERO} when the battery is empty
   */
  @Override
  Vector3D ownForces();

  /**
   * Returns the thrust the rotors make right now, without any other force of the drone's own
   * such as lift. This is the force {@link #ownForces()} starts from.
   *
   * <p>The default treats all of {@link #ownForces()} as thrust.
   *
   * @return the thrust in newtons, {@link Vector3D#ZERO} when the battery is empty
   */
  default Vector3D getThrust() {
    return ownForces();
  }

  /**
   * Returns whether the physics engine should move this drone.
   *
   * @return {@code false} while the drone is idle, landed or crashed
   */
  @Override
  boolean isActive();
}
