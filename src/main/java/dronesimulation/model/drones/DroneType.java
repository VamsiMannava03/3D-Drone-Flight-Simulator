package dronesimulation.model.drones;

import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Wing;

/**
 * The kinds of drone, each with default specifications.
 */
public enum DroneType {

  /** A 1.5 kg quadcopter: 30 N of thrust, and a 50 Wh battery drawing 300 W at full throttle. */
  QUADCOPTER(1.5, 30, 0.3, new DragArea(0.02, 0.05), 50, 300, Wing.NONE),

  /** A 2.5 kg hexacopter: 60 N of thrust, and an 80 Wh battery drawing 600 W at full throttle. */
  HEXACOPTER(2.5, 60, 0.45, new DragArea(0.03, 0.08), 80, 600, Wing.NONE),

  /**
   * A 2 kg fixed-wing drone: 12 N of thrust, a 0.30 m² wing of aspect ratio 6 that stalls at 14
   * degrees, and a 50 Wh battery drawing 200 W at full throttle. Its thrust cannot lift it, so it
   * is launched by catapult.
   */
  FIXED_WING(2, 12, 0.67, new DragArea(0.012, 0.02), 50, 200,
      new Wing(0.30, 6, Math.toRadians(14), 0.8));

  private final double mass;
  private final double maxThrust;
  private final double radius;
  private final DragArea dragArea;
  private final double batteryCapacity;
  private final double fullThrottlePower;
  private final Wing wing;

  DroneType(double mass, double maxThrust, double radius, DragArea dragArea,
      double batteryCapacity, double fullThrottlePower, Wing wing) {
    this.mass = mass;
    this.maxThrust = maxThrust;
    this.radius = radius;
    this.dragArea = dragArea;
    this.batteryCapacity = batteryCapacity;
    this.fullThrottlePower = fullThrottlePower;
    this.wing = wing;
  }

  /**
   * Returns the wing.
   *
   * @return the wing; {@link Wing#NONE} for a multirotor
   */
  public Wing wing() {
    return wing;
  }

  /**
   * Returns the default mass.
   *
   * @return the mass in kilograms
   */
  public double mass() {
    return mass;
  }

  /**
   * Returns the default maximum thrust.
   *
   * @return the thrust in newtons
   */
  public double maxThrust() {
    return maxThrust;
  }

  /**
   * Returns the default collision radius.
   *
   * @return the radius in metres
   */
  public double radius() {
    return radius;
  }

  /**
   * Returns the default drag area.
   *
   * @return the drag area
   */
  public DragArea dragArea() {
    return dragArea;
  }

  /**
   * Returns the default battery capacity.
   *
   * @return the capacity in watt-hours
   */
  public double batteryCapacity() {
    return batteryCapacity;
  }

  /**
   * Returns the default power drawn at full throttle.
   *
   * @return the power in watts
   */
  public double fullThrottlePower() {
    return fullThrottlePower;
  }

  /**
   * Creates a full battery with this type's default capacity and power.
   *
   * @return a new battery
   */
  public Battery newBattery() {
    return new Battery(batteryCapacity, fullThrottlePower);
  }
}
