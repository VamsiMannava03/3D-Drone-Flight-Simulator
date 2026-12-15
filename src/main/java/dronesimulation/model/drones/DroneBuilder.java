package dronesimulation.model.drones;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.DragArea;
import java.util.Objects;

/**
 * Builds drones step by step (Builder pattern).
 *
 * <p>Every value starts at the type's default from {@link DroneType}, and the position starts at
 * the origin, so only the values that differ need setting. Values are checked when
 * {@link #build()} is called. Each build gives a new drone with its own full battery.
 */
public final class DroneBuilder {

  private final DroneType type;
  private final String id;
  private double mass;
  private double maxThrust;
  private double radius;
  private DragArea dragArea;
  private double batteryCapacity;
  private double fullThrottlePower;
  private double charge = 1;
  private Vector3D position = Vector3D.ZERO;

  /**
   * Starts a builder with the type's defaults.
   *
   * @param type the kind of drone, not {@code null}
   * @param id the drone's unique id; checked when the drone is built
   * @throws NullPointerException if the type is {@code null}
   */
  public DroneBuilder(DroneType type, String id) {
    this.type = Objects.requireNonNull(type, "type must not be null");
    this.id = id;
    this.mass = type.mass();
    this.maxThrust = type.maxThrust();
    this.radius = type.radius();
    this.dragArea = type.dragArea();
    this.batteryCapacity = type.batteryCapacity();
    this.fullThrottlePower = type.fullThrottlePower();
  }

  /**
   * Sets the mass without payload.
   *
   * @param mass the mass in kilograms
   * @return this builder
   */
  public DroneBuilder mass(double mass) {
    this.mass = mass;
    return this;
  }

  /**
   * Sets the maximum thrust.
   *
   * @param maxThrust the thrust in newtons
   * @return this builder
   */
  public DroneBuilder maxThrust(double maxThrust) {
    this.maxThrust = maxThrust;
    return this;
  }

  /**
   * Sets the collision radius.
   *
   * @param radius the radius in metres
   * @return this builder
   */
  public DroneBuilder radius(double radius) {
    this.radius = radius;
    return this;
  }

  /**
   * Sets how much the drone resists the air.
   *
   * @param dragArea the drag area
   * @return this builder
   */
  public DroneBuilder dragArea(DragArea dragArea) {
    this.dragArea = dragArea;
    return this;
  }

  /**
   * Sets the battery.
   *
   * @param capacity the capacity in watt-hours
   * @param fullThrottlePower the power drawn at full throttle, in watts
   * @return this builder
   */
  public DroneBuilder battery(double capacity, double fullThrottlePower) {
    this.batteryCapacity = capacity;
    this.fullThrottlePower = fullThrottlePower;
    return this;
  }

  /**
   * Sets how full the battery starts, for a drone sent out without a full charge.
   *
   * @param level from 0.0 (empty) to 1.0 (full); checked when the drone is built
   * @return this builder
   */
  public DroneBuilder charge(double level) {
    this.charge = level;
    return this;
  }

  /**
   * Sets the starting position.
   *
   * @param position the position in metres
   * @return this builder
   */
  public DroneBuilder position(Vector3D position) {
    this.position = position;
    return this;
  }

  /**
   * Builds a new idle drone at rest, its battery full unless {@link #charge(double)} said
   * otherwise.
   *
   * @return the drone
   * @throws NullPointerException if the id, drag area or position is {@code null}
   * @throws IllegalArgumentException if the id is blank or has a line break, or a number is out of
   *     range
   */
  public Drone build() {
    Battery battery = new Battery(batteryCapacity, fullThrottlePower, charge);
    return switch (type) {
      case QUADCOPTER -> new Quadcopter(id, mass, maxThrust, radius, dragArea, battery, position);
      case HEXACOPTER -> new Hexacopter(id, mass, maxThrust, radius, dragArea, battery, position);
      case FIXED_WING ->
          new FixedWing(id, mass, maxThrust, radius, dragArea, type.wing(), battery, position);
    };
  }
}
