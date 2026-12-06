package dronesimulation.model.physics;

import dronesimulation.model.Vector3D;
import java.util.Objects;

/**
 * Air drag that depends on the air density and on each body's own drag area.
 *
 * <p>For a body moving at {@code v} through wind {@code w}, with {@code v_rel = v - w} and the
 * density {@code rho} taken at the body's altitude:
 *
 * <pre>
 *   F = -0.5 * rho * |v_rel| * (A_h * v_rel.x, A_h * v_rel.y, A_v * v_rel.z)
 * </pre>
 *
 * <p>where {@code A_h} and {@code A_v} are the body's horizontal and vertical {@link DragArea}.
 * When both areas are equal this is the same as {@link QuadraticDrag} with {@code k = 0.5 * rho *
 * A}. When they differ the force is not exactly opposite to the motion: a flat body moving
 * diagonally is slowed more vertically than horizontally.
 *
 * <p>Use either this or {@link QuadraticDrag} in an engine, not both, or drag is applied twice.
 * Limitations: bodies have no rotation, so tilting does not change the areas, and the drag of
 * spinning rotors is not modelled.
 */
public final class AtmosphericDrag implements Force {

  private final Atmosphere atmosphere;
  private final WindField wind;

  /**
   * Creates drag in still air.
   *
   * @param atmosphere the atmosphere that supplies the density, not {@code null}
   * @throws NullPointerException if the atmosphere is {@code null}
   */
  public AtmosphericDrag(Atmosphere atmosphere) {
    this(atmosphere, NoWind.INSTANCE);
  }

  /**
   * Creates drag in the given wind.
   *
   * @param atmosphere the atmosphere that supplies the density, not {@code null}
   * @param wind the wind that supplies the air velocity, not {@code null}
   * @throws NullPointerException if the atmosphere or the wind is {@code null}
   */
  public AtmosphericDrag(Atmosphere atmosphere, WindField wind) {
    this.atmosphere = Objects.requireNonNull(atmosphere, "atmosphere must not be null");
    this.wind = Objects.requireNonNull(wind, "wind must not be null");
  }

  /**
   * Returns the atmosphere this drag uses.
   *
   * @return the atmosphere
   */
  public Atmosphere getAtmosphere() {
    return atmosphere;
  }

  /**
   * Returns the wind this drag uses.
   *
   * @return the wind field
   */
  public WindField getWind() {
    return wind;
  }

  @Override
  public Vector3D compute(PhysicsBody body) {
    Vector3D position = body.getPosition();
    Vector3D relative = body.getVelocity().subtract(wind.airVelocityAt(position));
    DragArea area = body.getDragArea();
    double factor = -0.5 * atmosphere.densityAt(position.z()) * relative.magnitude();
    return new Vector3D(
        factor * area.horizontal() * relative.x(),
        factor * area.horizontal() * relative.y(),
        factor * area.vertical() * relative.z());
  }
}
