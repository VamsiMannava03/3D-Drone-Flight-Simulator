package dronesimulation.model.physics;

import dronesimulation.model.Vector3D;
import java.util.Objects;

/**
 * The force a wing makes: lift, and the drag that comes with it.
 *
 * <p>For a body with a {@link Wing}, the airflow is the body's velocity minus the wind, and the
 * angle of attack is the angle between the body's nose ({@link PhysicsBody#getNoseDirection()})
 * and that airflow. With the dynamic pressure {@code q = rho V^2 / 2}, where {@code rho} is the
 * air density at the body's altitude and {@code V} the airspeed, the lift is {@code q S C_L}, at
 * right angles to the airflow on the side the nose points to, and the wing's drag is
 * {@code q S C_D}, against the airflow, where {@code C_D} is the induced drag plus, once the wing
 * has stalled, flat-plate drag (see {@link Wing#dragCoefficient(double)}). Bodies have no
 * rotation, so the model assumes no sideslip: the nose, the airflow and the lift lie in one plane,
 * and tilting the nose sideways banks the lift. Only the nose's direction matters, not its length.
 * A body without a wing, with no airflow, or with its nose along the airflow feels nothing.
 *
 * <p>Parasitic drag is not included: {@link AtmosphericDrag} adds it from the body's drag area.
 * That area should hold only a small vertical part (the fuselage), because the wing's answer to a
 * vertical airflow is already in its lift and its stall drag here.
 */
public final class LiftForce implements Force {

  private final Atmosphere atmosphere;
  private final WindField wind;

  /**
   * Creates the lift force in still air.
   *
   * @param atmosphere the atmosphere that supplies the density, not {@code null}
   * @throws NullPointerException if the atmosphere is {@code null}
   */
  public LiftForce(Atmosphere atmosphere) {
    this(atmosphere, NoWind.INSTANCE);
  }

  /**
   * Creates the lift force with a wind, so a wing feels the airspeed rather than its ground
   * speed.
   *
   * @param atmosphere the atmosphere that supplies the density, not {@code null}
   * @param wind the wind, not {@code null}
   * @throws NullPointerException if the atmosphere or the wind is {@code null}
   */
  public LiftForce(Atmosphere atmosphere, WindField wind) {
    this.atmosphere = Objects.requireNonNull(atmosphere, "atmosphere must not be null");
    this.wind = Objects.requireNonNull(wind, "wind must not be null");
  }

  /**
   * Returns the atmosphere this force uses.
   *
   * @return the atmosphere
   */
  public Atmosphere getAtmosphere() {
    return atmosphere;
  }

  /**
   * Returns the wind this force uses.
   *
   * @return the wind field
   */
  public WindField getWind() {
    return wind;
  }

  /**
   * Returns the wing's lift and drag on the body, from its velocity relative to the air.
   *
   * @param body the body, not {@code null}
   * @return the force in newtons; {@link Vector3D#ZERO} for a body without a wing, one at rest
   *     in the air, or one whose nose points along the airflow
   */
  @Override
  public Vector3D compute(PhysicsBody body) {
    Wing wing = body.getWing();
    if (!wing.hasLift()) {
      return Vector3D.ZERO;
    }
    Vector3D position = body.getPosition();
    Vector3D air = body.getVelocity().subtract(wind.airVelocityAt(position));
    double airspeed = air.magnitude();
    if (airspeed == 0) {
      return Vector3D.ZERO;
    }
    Vector3D flow = air.normalize();
    Vector3D nose = body.getNoseDirection();
    double along = nose.dot(flow);
    // the part of the nose at right angles to the airflow: the lift points this way
    Vector3D across = nose.subtract(flow.scale(along));
    double angleOfAttack = Math.atan2(across.magnitude(), along);
    double lift = wing.liftCoefficient(angleOfAttack);
    double drag = wing.dragCoefficient(angleOfAttack);
    if (lift == 0 && drag == 0) {
      return Vector3D.ZERO;
    }
    double pressureTimesArea =
        0.5 * atmosphere.densityAt(position.z()) * airspeed * airspeed * wing.area();
    Vector3D dragForce = flow.scale(-pressureTimesArea * drag);
    if (lift == 0) {
      return dragForce;
    }
    return across.normalize().scale(pressureTimesArea * lift).add(dragForce);
  }
}
