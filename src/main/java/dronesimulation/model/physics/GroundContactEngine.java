package dronesimulation.model.physics;

import dronesimulation.model.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Adds the ground to another physics engine (Decorator pattern).
 *
 * <p>The ground is the plane {@code z = 0}. After the wrapped engine has moved the bodies, every
 * active body at or below the ground is put back on it. A body that was moving down has been
 * pushed into the ground: its velocity is set to zero, and it is then told how fast it was moving
 * down through {@link PhysicsBody#onGroundContact(double)}. The ground does not bounce bodies
 * back. There is no friction model. The velocity of a body pushed into the ground is cleared after
 * that step's movement, so a body pressed down while also pushed sideways (by wind or tilted
 * thrust) only creeps by {@code a * dt * dt} per step, where {@code a} is its sideways
 * acceleration. A body on the ground whose net vertical force is zero or upward is not pushed in,
 * so it is not held and can slide. A body below the ground that is already moving up is only
 * lifted out and keeps its velocity. Only the vertical speed is reported.
 *
 * <p>The reported speed is the downward speed after the wrapped engine's step. With
 * {@link OwnPhysicsEngine} (semi-implicit Euler) that is the speed used to move the body into the
 * ground, and it can be slightly above or below the exact continuous value: for a body falling
 * from rest under a constant downward acceleration {@code a}, it is less than {@code a * dt} above
 * and less than {@code a * dt / 2} below the exact {@code sqrt(2 a h)}. In free fall at the
 * standard step, {@code a * dt} is 0.098 m/s.
 *
 * <p>Physics only reports: a drone decides itself whether the contact is a landing or a crash. An
 * active body resting on the ground is reported every step in which its net force pushes it down,
 * for example under its weight. A body leaving the ground, such as a drone taking off with enough
 * thrust, is above the ground after the step and is not reported, and a body on the ground that is
 * not moving down is never reported, so the speed is always positive. All bodies are put on the
 * ground before any of them is told, and they are told in the order the wrapped engine lists them
 * (for {@link OwnPhysicsEngine}, the order they were added), so the results stay deterministic.
 * Every body pushed in during a step is told, even if an earlier report in the same step removed
 * it from the engine; a body moved below the ground by a report stays there until the next step.
 */
public final class GroundContactEngine implements PhysicsEngine {

  /** The height of the ground, in metres. */
  public static final double GROUND_LEVEL = 0;

  private final PhysicsEngine wrapped;

  /**
   * Adds the ground to an engine.
   *
   * @param wrapped the engine that applies the forces and moves the bodies, not {@code null}
   * @throws NullPointerException if the engine is {@code null}
   */
  public GroundContactEngine(PhysicsEngine wrapped) {
    this.wrapped = Objects.requireNonNull(wrapped, "wrapped engine must not be null");
  }

  @Override
  public void addBody(PhysicsBody body) {
    wrapped.addBody(body);
  }

  @Override
  public boolean removeBody(PhysicsBody body) {
    return wrapped.removeBody(body);
  }

  @Override
  public List<PhysicsBody> getBodies() {
    return wrapped.getBodies();
  }

  /**
   * Moves the bodies with the wrapped engine, then puts every active body that ended at or below
   * the ground back on it and reports the ones that were pushed into it.
   *
   * @param dt the time step in seconds, must be positive and finite
   * @throws IllegalArgumentException if {@code dt} is not positive and finite
   */
  @Override
  public void step(double dt) {
    wrapped.step(dt);
    List<Contact> contacts = new ArrayList<>();
    for (PhysicsBody body : wrapped.getBodies()) {
      Vector3D position = body.getPosition();
      if (!body.isActive() || position.z() > GROUND_LEVEL) {
        continue;
      }
      body.setPosition(new Vector3D(position.x(), position.y(), GROUND_LEVEL));
      double verticalVelocity = body.getVelocity().z();
      if (verticalVelocity < 0) {
        body.setVelocity(Vector3D.ZERO);
        contacts.add(new Contact(body, -verticalVelocity));
      }
    }
    for (Contact contact : contacts) {
      contact.body().onGroundContact(contact.speed());
    }
  }

  /** A body that was pushed into the ground this step, and how fast it was moving down. */
  private record Contact(PhysicsBody body, double speed) {
  }
}
