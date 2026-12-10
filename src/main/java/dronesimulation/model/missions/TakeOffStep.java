package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FixedWingController;
import dronesimulation.model.control.FixedWingGains;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.physics.PhysicsConstants;

/**
 * Takes off and climbs straight up to a target altitude, then switches the drone to flying.
 *
 * <p>A fixed-wing drone is launched by catapult instead, climbs ahead, and counts as flying once it
 * reaches the altitude; it then circles above its launch point. Started with the air it flies in
 * ({@link #start(Drone, AirData)}), the catapult is first turned into the wind.
 */
public final class TakeOffStep implements MissionStep {

  /** How close to the altitude, in metres and in m/s, counts as having arrived. */
  static final double TOLERANCE = 0.5;

  /** The lowest altitude allowed, so the climb cannot count as done while still on the ground. */
  public static final double MIN_ALTITUDE = 2 * TOLERANCE;

  private final double altitude;
  private FlightController controller = NullFlightController.INSTANCE;
  private boolean done;

  /**
   * Creates the step.
   *
   * @param altitude the altitude to climb to, in metres, finite and at least
   *     {@link #MIN_ALTITUDE}
   * @throws IllegalArgumentException if the altitude is below {@link #MIN_ALTITUDE} or not finite
   */
  public TakeOffStep(double altitude) {
    if (!Double.isFinite(altitude) || altitude < MIN_ALTITUDE) {
      throw new IllegalArgumentException(
          "Altitude must be finite and at least " + MIN_ALTITUDE + " m but was " + altitude);
    }
    this.altitude = altitude;
  }

  /**
   * Returns the target altitude.
   *
   * @return the altitude in metres
   */
  public double getAltitude() {
    return altitude;
  }

  /**
   * {@inheritDoc}
   *
   * @return {@code true} if the drone's thrust can lift its mass, payload included
   */
  @Override
  public boolean isValidFor(Drone drone) {
    return Planes.isPlane(drone)
        || drone.getMaxThrust() > drone.getMass() * PhysicsConstants.GRAVITY;
  }

  /**
   * Starts the take-off and aims straight above the drone's position.
   *
   * @throws IllegalStateException if the drone cannot take off in its current state or is too
   *     heavy to lift
   */
  @Override
  public void start(Drone drone) {
    start(drone, AirData.CALM);
  }

  /**
   * Starts this step knowing the air: a plane's controller gets it, so it knows the wind.
   *
   * @param drone the drone to act on, not {@code null}
   * @param air the atmosphere and wind the drone flies in, not {@code null}
   * @throws IllegalStateException if the drone cannot take off in its current state or is too
   *     heavy to lift
   */
  @Override
  public void start(Drone drone, AirData air) {
    if (Planes.isPlane(drone)) {
      Planes.faceIntoTheWind(drone, air);
    }
    drone.takeOff();
    done = false;
    Vector3D p = drone.getPosition();
    Vector3D above = new Vector3D(p.x(), p.y(), altitude);
    controller = Planes.isPlane(drone)
        ? new FixedWingController(above, Planes.circleRadius(above, air),
            FixedWingGains.DEFAULT, air)
        : new HoverController(above);
  }

  @Override
  public void execute(Drone drone, double dt) {
    boolean high = Math.abs(drone.getPosition().z() - altitude) <= TOLERANCE;
    boolean steady = Math.abs(drone.getVelocity().z()) <= TOLERANCE;
    // a plane cannot stand still, so reaching the altitude is enough
    boolean reached = Planes.isPlane(drone)
        ? drone.getPosition().z() >= altitude - TOLERANCE
        : high && steady;
    if (!done && reached) {
      drone.climbComplete();
      done = true;
    }
  }

  @Override
  public boolean isComplete(Drone drone) {
    return done;
  }

  @Override
  public MissionStep copy() {
    return new TakeOffStep(altitude);
  }

  @Override
  public FlightController controller() {
    return controller;
  }
}
