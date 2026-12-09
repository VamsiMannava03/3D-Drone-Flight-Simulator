package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Objects;
import java.util.Optional;

/**
 * Holds a drone at one point in the air, against wind and drag.
 *
 * <p>The drone flies to the point, asked to stay within the speed limits of its
 * {@link ControlGains} and never tilting past its tilt limit, and then stays there; the integral
 * learns a steady wind and cancels it. A hover has no end, so {@link #hasArrived(Drone)} is
 * always {@code false}. The controller remembers its integral between steps: use one controller
 * per drone and call {@link #reset()} when it is assigned again. Not thread safe.
 *
 * <p>A drone that is not active (idle, landed or crashed) gets {@link ControlCommand#IDLE}, and
 * the time it spends parked does not build up the integral.
 */
public final class HoverController implements FlightController {

  private final Vector3D target;
  private final PositionLoop loop;

  /**
   * Creates a hover controller with the default gains.
   *
   * @param target the point to hold, not {@code null}
   * @throws NullPointerException if the point is {@code null}
   */
  public HoverController(Vector3D target) {
    this(target, ControlGains.DEFAULT);
  }

  /**
   * Creates a hover controller.
   *
   * @param target the point to hold, not {@code null}
   * @param gains the tuning, not {@code null}
   * @throws NullPointerException if the point or the gains are {@code null}
   */
  public HoverController(Vector3D target, ControlGains gains) {
    this.target = Objects.requireNonNull(target, "target must not be null");
    this.loop = PositionLoop.threeAxis(gains);
  }

  /**
   * Returns the point this controller holds.
   *
   * @return the target point
   */
  public Vector3D getTarget() {
    return target;
  }

  /**
   * Returns the point this controller holds.
   *
   * @return the target point, never empty
   */
  @Override
  public Optional<Vector3D> target() {
    return Optional.of(target);
  }

  /**
   * Returns the tuning.
   *
   * @return the gains
   */
  public ControlGains getGains() {
    return loop.getGains();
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
