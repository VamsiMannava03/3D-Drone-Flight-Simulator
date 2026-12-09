package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.physics.PhysicsConstants;

/**
 * Takes off and climbs straight up to a target altitude, then switches the drone to flying.
 */
public final class TakeOffStep implements MissionStep {

  /** How close to the altitude, in metres and in m/s, counts as having arrived. */
  static final double TOLERANCE = 0.5;

  private final double altitude;
  private FlightController controller = NullFlightController.INSTANCE;
  private boolean done;

  /**
   * Creates the step.
   *
   * @param altitude the altitude to climb to, in metres, positive and finite
   * @throws IllegalArgumentException if the altitude is not positive and finite
   */
  public TakeOffStep(double altitude) {
    if (!Double.isFinite(altitude) || altitude <= 0) {
      throw new IllegalArgumentException(
          "Altitude must be positive and finite but was " + altitude);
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
    return drone.getMaxThrust() > drone.getMass() * PhysicsConstants.GRAVITY;
  }

  /**
   * Starts the take-off and aims straight above the drone's position.
   *
   * @throws IllegalStateException if the drone cannot take off in its current state
   */
  @Override
  public void start(Drone drone) {
    drone.takeOff();
    done = false;
    Vector3D p = drone.getPosition();
    controller = new HoverController(new Vector3D(p.x(), p.y(), altitude));
  }

  @Override
  public void execute(Drone drone, double dt) {
    boolean high = Math.abs(drone.getPosition().z() - altitude) <= TOLERANCE;
    boolean steady = Math.abs(drone.getVelocity().z()) <= TOLERANCE;
    if (!done && high && steady) {
      drone.climbComplete();
      done = true;
    }
  }

  @Override
  public boolean isComplete(Drone drone) {
    return done;
  }

  @Override
  public FlightController controller() {
    return controller;
  }
}
