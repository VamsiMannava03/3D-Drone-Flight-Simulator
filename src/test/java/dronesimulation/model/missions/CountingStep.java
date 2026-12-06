package dronesimulation.model.missions;

import dronesimulation.model.drones.Drone;

/**
 * A test step that completes after a set number of executions.
 */
final class CountingStep implements MissionStep {

  private final int needed;
  private int executions;

  CountingStep(int needed) {
    this.needed = needed;
  }

  int executions() {
    return executions;
  }

  @Override
  public boolean isValidFor(Drone drone) {
    return true;
  }

  @Override
  public void execute(Drone drone) {
    executions++;
  }

  @Override
  public boolean isComplete(Drone drone) {
    return executions >= needed;
  }
}
