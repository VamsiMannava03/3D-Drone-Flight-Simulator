package dronesimulation.model.drones;

import dronesimulation.model.Vector3D;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.NullEventPublisher;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Shared behavior of every drone type (Template Method pattern).
 *
 * <p>Holds the throttle, thrust direction and lifecycle state, and applies the landing rule.
 * {@link #ownForces()} is the template: it adds the thrust and the type's {@link #extraForces()}.
 * A fixed wing's lift is not one of them: it needs the air, so the engine's
 * {@link dronesimulation.model.physics.LiftForce} adds it from {@link #getWing()}. The nose
 * follows the thrust direction ({@link #getNoseDirection()}), so a fixed-wing type only needs to
 * override {@link #getWing()}. A new drone starts idle and at rest, with the throttle off and
 * pointing up.
 *
 * <p>It reports take-off, landing, crash, low battery, an empty battery and payload drops to its
 * {@link EventPublisher}, once each time they happen. Low battery is reported when the level
 * drops below {@link #LOW_BATTERY_LEVEL}, and again at each take-off while it is below, so
 * listeners hear it on every flight that starts low.
 */
public abstract class AbstractDrone implements Drone {

  /** The fastest downward speed, in m/s, at which a drone lands instead of crashing. */
  public static final double SAFE_LANDING_SPEED = 3.0;

  /** The battery level, from 0.0 to 1.0, below which the drone reports low battery. */
  public static final double LOW_BATTERY_LEVEL = 0.2;

  private final String id;
  private final double mass;
  private final double maxThrust;
  private final double radius;
  private final DragArea dragArea;
  private final Battery battery;
  private Payload payload;
  private Vector3D position;
  private Vector3D velocity = Vector3D.ZERO;
  private double throttle;
  private Vector3D thrustDirection = Vector3D.UP;
  private DroneState state = IdleState.INSTANCE;
  private EventPublisher events = NullEventPublisher.INSTANCE;

  /**
   * Creates an idle drone at rest.
   *
   * @param id the unique id, not blank
   * @param mass the mass without payload in kilograms, positive and finite
   * @param maxThrust the maximum thrust in newtons, positive and finite
   * @param radius the collision radius in metres, positive and finite
   * @param dragArea how much the drone resists the air, not {@code null}
   * @param battery the drone's own battery, not {@code null} and not shared with another drone
   * @param position the starting position in metres, not {@code null}
   * @throws NullPointerException if any object argument is {@code null}
   * @throws IllegalArgumentException if the id is blank or has a line break, or a number is out of
   *     range
   */
  protected AbstractDrone(String id, double mass, double maxThrust, double radius,
      DragArea dragArea, Battery battery, Vector3D position) {
    Objects.requireNonNull(id, "id must not be null");
    if (id.isBlank()) {
      throw new IllegalArgumentException("id must not be blank");
    }
    if (id.indexOf('\n') >= 0 || id.indexOf('\r') >= 0) {
      throw new IllegalArgumentException("id must not contain line breaks");
    }
    this.id = id;
    this.mass = requirePositive("Mass", mass);
    this.maxThrust = requirePositive("Max thrust", maxThrust);
    this.radius = requirePositive("Radius", radius);
    this.dragArea = Objects.requireNonNull(dragArea, "dragArea must not be null");
    this.battery = Objects.requireNonNull(battery, "battery must not be null");
    setPosition(position);
  }

  /**
   * Returns the forces this type adds on top of thrust. Lift is not one of them: it comes from
   * {@link dronesimulation.model.physics.LiftForce} and {@link #getWing()}.
   *
   * @return the extra force in newtons; {@link Vector3D#ZERO} here
   */
  protected Vector3D extraForces() {
    return Vector3D.ZERO;
  }

  @Override
  public final Vector3D ownForces() {
    return getThrust().add(extraForces());
  }

  @Override
  public final Vector3D getThrust() {
    return !battery.isEmpty() ? thrustDirection.scale(throttle * maxThrust) : Vector3D.ZERO;
  }

  @Override
  public String getId() {
    return id;
  }

  @Override
  public DroneState getState() {
    return state;
  }

  @Override
  public double getBatteryLevel() {
    return battery.getLevel();
  }

  @Override
  public double getBatteryCapacity() {
    return battery.getCapacity();
  }

  @Override
  public double getMaxThrust() {
    return maxThrust;
  }

  @Override
  public double getRadius() {
    return radius;
  }

  @Override
  public double getThrottle() {
    return throttle;
  }

  @Override
  public void setThrottle(double throttle) {
    if (!(throttle >= 0 && throttle <= 1)) {
      throw new IllegalArgumentException("Throttle must be from 0.0 to 1.0 but was " + throttle);
    }
    this.throttle = throttle;
  }

  /**
   * Returns the direction the nose points in: the thrust direction, since a fixed-wing drone's
   * propeller pushes along its nose. It only matters for a drone with a wing.
   *
   * @return the thrust direction
   */
  @Override
  public Vector3D getNoseDirection() {
    return getThrustDirection();
  }

  @Override
  public Vector3D getThrustDirection() {
    return thrustDirection;
  }

  @Override
  public void setThrustDirection(Vector3D direction) {
    Objects.requireNonNull(direction, "direction must not be null");
    if (direction.magnitude() == 0) {
      throw new IllegalArgumentException("direction must not be the zero vector");
    }
    thrustDirection = direction.normalize();
  }

  /**
   * {@inheritDoc}
   *
   * <p>The battery drains at the current throttle only while the drone is active, so a drone on
   * the ground keeps its charge. Once it is empty, {@link #ownForces()} gives no thrust.
   */
  @Override
  public void update(double dt) {
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("dt must be positive and finite but was " + dt);
    }
    if (isActive()) {
      double before = battery.getLevel();
      battery.drain(throttle, dt);
      if (before >= LOW_BATTERY_LEVEL && battery.getLevel() < LOW_BATTERY_LEVEL) {
        reportLowBattery();
      }
      if (before > 0 && battery.isEmpty()) {
        publish(SimulationEventType.BATTERY_DEPLETED, "");
      }
    }
  }

  /**
   * {@inheritDoc}
   *
   * <p>On a soft touchdown the drone stops and its throttle is turned off; a drone that was still
   * flying goes through landing first.
   */
  @Override
  public void onGroundContact(double verticalSpeed) {
    if (!Double.isFinite(verticalSpeed) || verticalSpeed < 0) {
      throw new IllegalArgumentException(
          "Vertical speed must be finite and not negative but was " + verticalSpeed);
    }
    if (!isActive()) {
      return;
    }
    if (verticalSpeed > SAFE_LANDING_SPEED) {
      crash(String.format(Locale.ROOT, "hit the ground at %.1f m/s", verticalSpeed));
      return;
    }
    if (state == TakingOffState.INSTANCE) {
      return;
    }
    if (state == FlyingState.INSTANCE) {
      land();
    }
    state = state.touchDown();
    velocity = Vector3D.ZERO;
    throttle = 0;
    publish(SimulationEventType.LANDED, "");
  }

  @Override
  public void takeOff() {
    if (battery.isEmpty()) {
      throw new IllegalStateException("Drone " + id + " cannot take off: its battery is empty");
    }
    checkCanTakeOff();
    state = state.takeOff();
    publish(SimulationEventType.TOOK_OFF, "");
    if (battery.getLevel() < LOW_BATTERY_LEVEL) {
      reportLowBattery();
    }
  }

  /**
   * Checks that the drone can leave the ground. Here its thrust must beat its weight; a type that
   * takes off another way overrides this. Missions skip the thrust check for any drone with a
   * wing, so a winged type that cannot lift itself must override this.
   *
   * @throws IllegalStateException if the drone is too heavy to lift
   */
  protected void checkCanTakeOff() {
    double weight = getMass() * PhysicsConstants.GRAVITY;
    if (weight >= maxThrust) {
      throw new IllegalStateException(String.format(Locale.ROOT,
          "Drone %s is too heavy to lift: it weighs %.1f N but has only %.1f N of thrust",
          id, weight, maxThrust));
    }
  }

  @Override
  public void climbComplete() {
    state = state.climbComplete();
  }

  @Override
  public void land() {
    state = state.land();
  }

  /**
   * {@inheritDoc}
   *
   * <p>It also turns the throttle off.
   */
  @Override
  public void crash() {
    crash("");
  }

  private void crash(String details) {
    state = state.crash();
    throttle = 0;
    publish(SimulationEventType.CRASHED, details);
  }

  /**
   * {@inheritDoc}
   *
   * @return {@code true} while taking off, flying or landing
   */
  @Override
  public boolean isActive() {
    return state == TakingOffState.INSTANCE
        || state == FlyingState.INSTANCE
        || state == LandingState.INSTANCE;
  }

  @Override
  public Vector3D getPosition() {
    return position;
  }

  @Override
  public void setPosition(Vector3D position) {
    this.position = Objects.requireNonNull(position, "position must not be null");
  }

  @Override
  public Vector3D getVelocity() {
    return velocity;
  }

  @Override
  public void setVelocity(Vector3D velocity) {
    this.velocity = Objects.requireNonNull(velocity, "velocity must not be null");
  }

  /**
   * {@inheritDoc}
   *
   * @return the drone's own mass plus the payload's, in kilograms
   */
  @Override
  public double getMass() {
    return payload == null ? mass : mass + payload.mass();
  }

  @Override
  public boolean isTakingOff() {
    return state == TakingOffState.INSTANCE;
  }

  @Override
  public boolean isFlying() {
    return state == FlyingState.INSTANCE;
  }

  @Override
  public boolean isLanded() {
    return state == LandedState.INSTANCE;
  }

  @Override
  public boolean isCrashed() {
    return state == CrashedState.INSTANCE;
  }

  @Override
  public Optional<Payload> getPayload() {
    return Optional.ofNullable(payload);
  }

  @Override
  public void attachPayload(Payload payload) {
    Objects.requireNonNull(payload, "payload must not be null");
    if (this.payload != null) {
      throw new IllegalStateException("Drone " + id + " already carries a payload");
    }
    if (state != IdleState.INSTANCE && state != LandedState.INSTANCE) {
      throw new IllegalStateException("Cannot attach a payload while " + state.name());
    }
    this.payload = payload;
  }

  @Override
  public void releasePayload() {
    if (payload == null) {
      throw new IllegalStateException("Drone " + id + " carries no payload");
    }
    if (state == CrashedState.INSTANCE) {
      throw new IllegalStateException("Cannot release a payload while CRASHED");
    }
    double released = payload.mass();
    payload = null;
    publish(SimulationEventType.PAYLOAD_DROPPED,
        String.format(Locale.ROOT, "%.1f kg", released));
  }

  @Override
  public void setEvents(EventPublisher events) {
    this.events = Objects.requireNonNull(events, "events must not be null");
  }

  @Override
  public DragArea getDragArea() {
    return dragArea;
  }

  private void reportLowBattery() {
    publish(SimulationEventType.LOW_BATTERY,
        String.format(Locale.ROOT, "%.1f%%", battery.getLevel() * 100));
  }

  private void publish(SimulationEventType type, String details) {
    events.publish(type, id, details);
  }

  private static double requirePositive(String name, double value) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be positive and finite but was " + value);
    }
    return value;
  }
}
