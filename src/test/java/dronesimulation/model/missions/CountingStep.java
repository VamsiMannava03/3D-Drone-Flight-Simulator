package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.drones.Drone;

/**
 * A test step that completes after a set number of executions.
 */
class CountingStep implements MissionStep {

  private final int needed;
  private final FlightController controller = new HoverController(Vector3D.ZERO);
  private int starts;
  private int executions;

  CountingStep(int needed) {
    this.needed = needed;
  }

  int executions() {
    return executions;
  }

  int starts() {
    return starts;
  }

  @Override
  public void start(Drone drone) {
    starts++;
  }

  @Override
  public boolean isValidFor(Drone drone) {
    return true;
  }

  @Override
  public void execute(Drone drone, double dt) {
    executions++;
  }

  /** Returns this step, so tests can count what the runner did with it. */
  @Override
  public MissionStep copy() {
    return this;
  }

  @Override
  public FlightController controller() {
    return controller;
  }

  @Override
  public boolean isComplete(Drone drone) {
    return executions >= needed;
  }
}
