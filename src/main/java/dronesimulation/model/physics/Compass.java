package dronesimulation.model.physics;

import dronesimulation.model.Vector3D;

/**
 * The eight main compass directions, in the simulation's frame (x east, y north).
 *
 * <p>Wind is named after where it comes <em>from</em>: a west wind comes from the west and blows
 * toward the east. Use {@link ConstantWind#from(Compass, double)} to turn that into an air
 * velocity, so the sign is never guessed by hand.
 */
public enum Compass {

  /** Toward +y. */
  NORTH(0, 1),
  /** Between north and east. */
  NORTH_EAST(Math.sqrt(0.5), Math.sqrt(0.5)),
  /** Toward +x. */
  EAST(1, 0),
  /** Between south and east. */
  SOUTH_EAST(Math.sqrt(0.5), -Math.sqrt(0.5)),
  /** Toward -y. */
  SOUTH(0, -1),
  /** Between south and west. */
  SOUTH_WEST(-Math.sqrt(0.5), -Math.sqrt(0.5)),
  /** Toward -x. */
  WEST(-1, 0),
  /** Between north and west. */
  NORTH_WEST(-Math.sqrt(0.5), Math.sqrt(0.5));

  private final Vector3D direction;

  Compass(double x, double y) {
    this.direction = new Vector3D(x, y, 0);
  }

  /**
   * Returns the horizontal unit vector pointing toward this direction.
   *
   * @return a unit vector with {@code z = 0}, for example {@code (1, 0, 0)} for {@link #EAST}
   */
  public Vector3D toward() {
    return direction;
  }
}
