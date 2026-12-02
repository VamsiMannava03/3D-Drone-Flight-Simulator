package dronesimulation.model.physics;

/**
 * How much a body resists the air, split into a horizontal and a vertical part.
 *
 * <p>Each value is the drag coefficient times the frontal area, {@code C_d * A}, in m². A flat
 * drone shows its wide top to the air when it climbs or sinks and only its thin side when it flies
 * forward, so its vertical value is larger than its horizontal one. The horizontal value is used
 * for motion along x and y, and the vertical value for motion along z. Bodies have no rotation, so
 * the split is fixed to the world axes.
 *
 * @param horizontal the drag area for motion along x and y, in m², finite and not negative
 * @param vertical the drag area for motion along z, in m², finite and not negative
 */
public record DragArea(double horizontal, double vertical) {

  /** No drag in any direction. */
  public static final DragArea NONE = new DragArea(0, 0);

  /**
   * Creates a drag area.
   *
   * @throws IllegalArgumentException if either value is negative or not finite
   */
  public DragArea {
    requireValid("Horizontal", horizontal);
    requireValid("Vertical", vertical);
  }

  /**
   * Returns a drag area that is the same in every direction, as for a sphere.
   *
   * @param area the drag area in m², finite and not negative
   * @return a drag area with {@code horizontal == vertical == area}
   * @throws IllegalArgumentException if the area is negative or not finite
   */
  public static DragArea uniform(double area) {
    return new DragArea(area, area);
  }

  private static void requireValid(String name, double value) {
    if (!Double.isFinite(value) || value < 0) {
      throw new IllegalArgumentException(
          name + " drag area must be finite and not negative but was " + value);
    }
  }
}
