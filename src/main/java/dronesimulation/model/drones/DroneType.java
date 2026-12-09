package dronesimulation.model.drones;

import dronesimulation.model.physics.DragArea;

/**
 * The kinds of drone, each with default specifications.
 */
public enum DroneType {

  /** A 1.5 kg quadcopter with 30 N of thrust and a 50 Wh battery drawing 300 W at full throttle. */
  QUADCOPTER(1.5, 30, 0.3, new DragArea(0.02, 0.05), 50, 300),

  /** A 2.5 kg hexacopter with 60 N of thrust and an 80 Wh battery drawing 600 W at full throttle. */
  HEXACOPTER(2.5, 60, 0.45, new DragArea(0.03, 0.08), 80, 600);

  private final double mass;
  private final double maxThrust;
  private final double radius;
  private final DragArea dragArea;
  private final double batteryCapacity;
  private final double fullThrottlePower;

  DroneType(double mass, double maxThrust, double radius, DragArea dragArea,
      double batteryCapacity, double fullThrottlePower) {
    this.mass = mass;
    this.maxThrust = maxThrust;
    this.radius = radius;
    this.dragArea = dragArea;
    this.batteryCapacity = batteryCapacity;
    this.fullThrottlePower = fullThrottlePower;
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
