package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;

/**
 * Holds a drone at one height and leaves its horizontal motion alone.
 *
 * <p>The thrust always points straight up, so wind carries the drone sideways; holding a full
 * position is the job of {@link HoverController}. Climbing and sinking are asked to stay within
 * the vertical speed limit of the {@link ControlGains}, and the integral cancels any steady
 * vertical push.
 * Altitude hold has no end, so {@link #hasArrived(Drone)} is always {@code false}. The controller
 * remembers its integral between steps: use one controller per drone and call {@link #reset()}
 * when it is assigned again. Not thread safe.
 *
 * <p>It reads the drone's position and velocity through its {@link NavigationSensors}, once each
 * per {@link #decide(Drone, double)} and not at all for a drone that is not active, and uses only
 * the height and the vertical speed; by default they are exact.
 *
 * <p>A drone that is not active (idle, landed or crashed) gets {@link ControlCommand#IDLE}, and
 * the time it spends parked does not build up the integral.
 */
public final class AltitudeHoldController implements FlightController {

  private final double altitude;
  private final Vector3D target;
  private final PositionLoop loop;

  /**
   * Creates an altitude-hold controller with the default gains.
   *
   * @param altitude the height to hold, in metres above the ground
   * @throws IllegalArgumentException if the height is not finite
   */
  public AltitudeHoldController(double altitude) {
    this(altitude, ControlGains.DEFAULT);
  }

  /**
   * Creates an altitude-hold controller.
   *
   * @param altitude the height to hold, in metres above the ground
   * @param gains the tuning, not {@code null}; its horizontal limits are not used
   * @throws IllegalArgumentException if the height is not finite
   * @throws NullPointerException if the gains are {@code null}
   */
  public AltitudeHoldController(double altitude, ControlGains gains) {
    this(altitude, gains, NavigationSensors.EXACT);
  }

  /**
   * Creates an altitude-hold controller that reads the drone through the given sensors. Only the
   * height of the position reading and the vertical part of the velocity reading are used.
   *
   * @param altitude the height to hold, in metres above the ground
   * @param gains the tuning, not {@code null}; its horizontal limits are not used
   * @param sensors the sensors to read the drone through, not {@code null}
   * @throws IllegalArgumentException if the height is not finite
   * @throws NullPointerException if the gains or the sensors are {@code null}
   */
  public AltitudeHoldController(double altitude, ControlGains gains, NavigationSensors sensors) {
    if (!Double.isFinite(altitude)) {
      throw new IllegalArgumentException("Altitude must be finite but was " + altitude);
    }
    this.altitude = altitude;
    this.target = new Vector3D(0, 0, altitude);
    this.loop = PositionLoop.verticalOnly(gains, sensors);
  }

  /**
   * Returns the height this controller holds.
   *
   * @return the altitude in metres
   */
  public double getAltitude() {
    return altitude;
  }

  /**
   * Returns the tuning.
   *
   * @return the gains
   */
  public ControlGains getGains() {
    return loop.getGains();
  }

  /**
   * Returns the sensors it reads the drone through.
   *
   * @return the sensors; {@link NavigationSensors#EXACT} unless others were given
   */
  public NavigationSensors getSensors() {
    return loop.getSensors();
  }

  @Override
  public ControlCommand decide(Drone drone, double dt) {
    return loop.command(drone, target, dt);
  }

  @Override
  public void reset() {
    loop.reset();
  }
}
