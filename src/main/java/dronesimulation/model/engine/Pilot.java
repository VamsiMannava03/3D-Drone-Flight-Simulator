package dronesimulation.model.engine;

import dronesimulation.model.control.FlightController;
import dronesimulation.model.drones.Drone;
import java.util.Objects;

/**
 * A drone together with the flight controller that flies it.
 *
 * @param drone the drone, not {@code null}
 * @param controller the controller that sets its throttle and thrust direction, not {@code null}
 */
public record Pilot(Drone drone, FlightController controller) {

  /**
   * Checks the parts.
   *
   * @throws NullPointerException if the drone or the controller is {@code null}
   */
  public Pilot {
    Objects.requireNonNull(drone, "drone must not be null");
    Objects.requireNonNull(controller, "controller must not be null");
  }
}
