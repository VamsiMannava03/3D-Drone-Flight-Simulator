package dronesimulation.model.missions;

import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;

/**
 * Releases the drone's payload where it is. It completes as soon as it starts. The drone then
 * holds there; a fixed-wing drone circles the spot.
 */
public final class DropPayloadStep implements MissionStep {

  private FlightController controller = NullFlightController.INSTANCE;
  private boolean done;

  /** Creates the step. */
  public DropPayloadStep() {
    // no settings
  }

  /**
   * {@inheritDoc}
   *
   * @return {@code true} if the drone carries a payload
   */
  @Override
  public boolean isValidFor(Drone drone) {
    return drone.getPayload().isPresent();
  }

  /**
   * Releases the payload and holds the drone's position.
   *
   * @throws IllegalStateException if the drone carries no payload or has crashed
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
   * @throws IllegalStateException if the drone carries no payload or has crashed
   */
  @Override
  public void start(Drone drone, AirData air) {
    drone.releasePayload();
    controller = Planes.holdAt(drone, drone.getPosition(), air);
    done = true;
  }

  @Override
  public void execute(Drone drone, double dt) {
    // the drop happens in start
  }

  @Override
  public boolean isComplete(Drone drone) {
    return done;
  }

  @Override
  public MissionStep copy() {
    return new DropPayloadStep();
  }

  @Override
  public FlightController controller() {
    return controller;
  }
}
