package dronesimulation.model.physics;

/**
 * The wing of a fixed-wing drone: the numbers {@link LiftForce} needs to work out its lift.
 *
 * <p>The lift coefficient {@code C_L} grows in a straight line with the angle of attack, the angle
 * between the nose and the airflow, up to the stall angle. The slope comes from lifting-line
 * theory for a finite wing, {@code 2 pi AR / (AR + 2)}, so a long, narrow wing (a high aspect
 * ratio) comes closer to the {@code 2 pi} of an endless one. Past the stall angle the air breaks
 * away from the top of the wing and the wing stalls: {@code C_L} drops to {@link #POST_STALL_LIFT}
 * of its maximum and then falls to zero at 90 degrees, where the wing meets the air flat on. Lift
 * also costs induced drag, with coefficient {@code C_L^2 / (pi e AR)}, so slow flight and tight
 * turns need more power. A stalled wing also drags like a flat plate tilted into the air,
 * {@link #FLAT_PLATE_DRAG} times {@code sin^2} of the angle, so a stalled drone falls more slowly
 * than with lift drag alone, though still too fast to land.
 *
 * <p>A wing either has all four values positive or is {@link #NONE}, with all four zero.
 *
 * @param area the wing area {@code S} in m², finite and not negative
 * @param aspectRatio the span squared over the area, {@code AR}, finite and not negative
 * @param stallAngle the angle of attack at which the wing stalls, in radians, at least 0 and
 *     below {@code pi / 2}
 * @param efficiency the span efficiency factor {@code e}, from 0 to 1
 */
public record Wing(double area, double aspectRatio, double stallAngle, double efficiency) {

  /** No wing: no lift and no induced drag. */
  public static final Wing NONE = new Wing(0, 0, 0, 0);

  /** The part of the maximum lift coefficient a wing keeps just past its stall angle. */
  public static final double POST_STALL_LIFT = 0.6;

  /** The drag coefficient of a stalled wing broadside to the air, as for a flat plate. */
  public static final double FLAT_PLATE_DRAG = 1.2;

  /**
   * Creates a wing.
   *
   * @throws IllegalArgumentException if a value is out of range or not finite, or if some values
   *     are zero and others are not
   */
  public Wing {
    requireAtLeastZero("Area", area);
    requireAtLeastZero("Aspect ratio", aspectRatio);
    requireAtLeastZero("Stall angle", stallAngle);
    requireAtLeastZero("Efficiency", efficiency);
    if (stallAngle >= Math.PI / 2) {
      throw new IllegalArgumentException("Stall angle must be below pi/2 but was " + stallAngle);
    }
    if (efficiency > 1) {
      throw new IllegalArgumentException("Efficiency must be at most 1 but was " + efficiency);
    }
    boolean none = area == 0 && aspectRatio == 0 && stallAngle == 0 && efficiency == 0;
    boolean whole = area > 0 && aspectRatio > 0 && stallAngle > 0 && efficiency > 0;
    if (!none && !whole) {
      throw new IllegalArgumentException(
          "A wing needs a positive area, aspect ratio, stall angle and efficiency, or all zero "
              + "for no wing");
    }
  }

  /**
   * Returns whether this wing gives lift, that is, whether it is not {@link #NONE}.
   *
   * @return {@code true} for a real wing
   */
  public boolean hasLift() {
    return area > 0;
  }

  /**
   * Returns how fast the lift coefficient grows with the angle of attack before the stall.
   *
   * @return {@code 2 pi AR / (AR + 2)} per radian; 0 for {@link #NONE}
   */
  public double liftSlope() {
    return 2 * Math.PI * aspectRatio / (aspectRatio + 2);
  }

  /**
   * Returns the largest lift coefficient, reached at the stall angle.
   *
   * @return the lift slope times the stall angle; 0 for {@link #NONE}
   */
  public double maxLiftCoefficient() {
    return liftSlope() * stallAngle;
  }

  /**
   * Returns the lift coefficient at an angle of attack.
   *
   * @param angleOfAttack the angle between the nose and the airflow, in radians, from 0 to pi
   * @return the slope times the angle up to the stall angle; past it, {@link #POST_STALL_LIFT} of
   *     the maximum, falling in a straight line to 0 at {@code pi / 2}; 0 from {@code pi / 2} on
   * @throws IllegalArgumentException if the angle is not between 0 and pi
   */
  public double liftCoefficient(double angleOfAttack) {
    if (!(angleOfAttack >= 0 && angleOfAttack <= Math.PI)) {
      throw new IllegalArgumentException(
          "Angle of attack must be from 0 to pi but was " + angleOfAttack);
    }
    if (angleOfAttack <= stallAngle) {
      return liftSlope() * angleOfAttack;
    }
    if (angleOfAttack >= Math.PI / 2) {
      return 0;
    }
    double leftToFlat = (Math.PI / 2 - angleOfAttack) / (Math.PI / 2 - stallAngle);
    return POST_STALL_LIFT * maxLiftCoefficient() * leftToFlat;
  }

  /**
   * Returns the induced-drag coefficient that comes with a lift coefficient.
   *
   * @param liftCoefficient the lift coefficient
   * @return {@code C_L^2 / (pi e AR)}; 0 for {@link #NONE}
   */
  public double inducedDragCoefficient(double liftCoefficient) {
    if (!hasLift()) {
      return 0;
    }
    return liftCoefficient * liftCoefficient / (Math.PI * efficiency * aspectRatio);
  }

  /**
   * Returns the drag coefficient the wing adds at an angle of attack: the induced drag of its
   * lift, plus flat-plate drag once it has stalled. The body's parasitic drag is not included.
   *
   * @param angleOfAttack the angle between the nose and the airflow, in radians, from 0 to pi
   * @return {@code C_L^2 / (pi e AR)}, plus {@code FLAT_PLATE_DRAG sin^2(angle)} past the stall
   *     angle; 0 for {@link #NONE}
   * @throws IllegalArgumentException if the angle is not between 0 and pi
   */
  public double dragCoefficient(double angleOfAttack) {
    double drag = inducedDragCoefficient(liftCoefficient(angleOfAttack));
    if (hasLift() && angleOfAttack > stallAngle) {
      double sine = Math.sin(angleOfAttack);
      drag += FLAT_PLATE_DRAG * sine * sine;
    }
    return drag;
  }

  /**
   * Returns the stall speed: the slowest airspeed at which the wing can carry a weight in level
   * flight, flying at the maximum lift coefficient.
   *
   * @param mass the mass carried, in kilograms, positive and finite
   * @param density the air density in kg/m³, positive and finite
   * @return {@code sqrt(2 m g / (rho S C_Lmax))} in m/s
   * @throws IllegalArgumentException if the mass or the density is not positive and finite
   * @throws IllegalStateException for {@link #NONE}, which has no stall speed
   */
  public double stallSpeed(double mass, double density) {
    requirePositive("Mass", mass);
    requirePositive("Density", density);
    if (!hasLift()) {
      throw new IllegalStateException("A body without a wing has no stall speed");
    }
    return Math.sqrt(
        2 * mass * PhysicsConstants.GRAVITY / (density * area * maxLiftCoefficient()));
  }

  private static void requireAtLeastZero(String name, double value) {
    if (!Double.isFinite(value) || value < 0) {
      throw new IllegalArgumentException(
          name + " must be finite and not negative but was " + value);
    }
  }

  private static void requirePositive(String name, double value) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be positive and finite but was " + value);
    }
  }
}
