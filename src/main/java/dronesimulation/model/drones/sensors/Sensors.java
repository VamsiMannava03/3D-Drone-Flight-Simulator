package dronesimulation.model.drones.sensors;

/**
 * Exact sensors that report a drone's true values. Wrap them in decorators to add errors.
 */
public final class Sensors {

  /** Reports the true position. */
  public static final Sensor POSITION = drone -> drone.getPosition();

  /** Reports the true velocity. */
  public static final Sensor VELOCITY = drone -> drone.getVelocity();

  private Sensors() {
    // constants only
  }
}
