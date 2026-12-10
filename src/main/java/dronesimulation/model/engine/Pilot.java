package dronesimulation.model.engine;

import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionRunner;
import java.util.Objects;
import java.util.Optional;

/**
 * A drone together with what flies it: a fixed flight controller, or a mission whose current step
 * picks the controller.
 *
 * @param drone the drone, not {@code null}
 * @param controller the controller that sets its throttle and thrust direction when there is no
 *     mission, not {@code null}
 * @param mission the mission it flies, if any; not {@code null}
 */
public record Pilot(Drone drone, FlightController controller, Optional<MissionRunner> mission) {

  /**
   * Checks the parts.
   *
   * @throws NullPointerException if any part is {@code null}
   */
  public Pilot {
    Objects.requireNonNull(drone, "drone must not be null");
    Objects.requireNonNull(controller, "controller must not be null");
    Objects.requireNonNull(mission, "mission must not be null");
  }

  /**
   * Creates a pilot that flies the drone with one fixed controller.
   *
   * @param drone the drone, not {@code null}
   * @param controller the controller, not {@code null}
   * @throws NullPointerException if either is {@code null}
   */
  public Pilot(Drone drone, FlightController controller) {
    this(drone, controller, Optional.empty());
  }

  /**
   * Creates a pilot that flies the drone through a mission.
   *
   * @param drone the drone, not {@code null}
   * @param plan the mission, not {@code null}
   * @return the pilot
   * @throws NullPointerException if either is {@code null}
   */
  public static Pilot onMission(Drone drone, MissionPlan plan) {
    return new Pilot(drone, NullFlightController.INSTANCE,
        Optional.of(new MissionRunner(plan, drone)));
  }

  /**
   * Creates a pilot that flies the drone through a mission, telling the mission's steps the air
   * the drone flies in, so a plane knows the wind. Pass the scenario's atmosphere and wind.
   *
   * @param drone the drone, not {@code null}
   * @param plan the mission, not {@code null}
   * @param air the atmosphere and wind, not {@code null}
   * @return the pilot
   * @throws NullPointerException if any argument is {@code null}
   */
  public static Pilot onMission(Drone drone, MissionPlan plan, AirData air) {
    return new Pilot(drone, NullFlightController.INSTANCE,
        Optional.of(new MissionRunner(plan, drone, air)));
  }

  /**
   * Returns the controller that flies the drone this step: the mission's current one, or the fixed
   * controller when there is no mission.
   *
   * @return the controller for this step
   */
  public FlightController flightController() {
    return mission.map(MissionRunner::getController).orElse(controller);
  }
}
