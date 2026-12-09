package dronesimulation.model.missions;

import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import java.util.List;
import java.util.Objects;

/**
 * Runs one mission plan on one drone, one step at a time.
 *
 * <p>Each simulation step, the loop calls {@link #update(double)}, which executes the current step
 * once, and then flies the drone with {@link #getController()}. When that step reports it is
 * complete, the runner moves on to the next. The mission ends when the last step completes or when
 * it is aborted, for example to send the drone home on low battery.
 */
public final class MissionRunner {

  private final List<MissionStep> steps;
  private final Drone drone;
  private int current;
  private boolean aborted;
  private boolean started;

  /**
   * Creates a runner that starts at the first step.
   *
   * @param plan the mission to run, not {@code null}
   * @param drone the drone that flies it, not {@code null}
   * @throws NullPointerException if either argument is {@code null}
   */
  public MissionRunner(MissionPlan plan, Drone drone) {
    this.steps = Objects.requireNonNull(plan, "plan must not be null").steps();
    this.drone = Objects.requireNonNull(drone, "drone must not be null");
  }

  /**
   * Runs the current step for one simulation step. Call it before {@link #getController()} each
   * step, even while the drone is inactive, since starting a take-off is done here. When a step
   * completes, the next one is started at once, so its controller is ready. The mission is
   * aborted if the drone has crashed, or if a step cannot start. Does nothing once the mission has
   * ended.
   *
   * @param dt the time step in seconds, positive and finite
   * @throws IllegalArgumentException if {@code dt} is not positive and finite
   * @throws IllegalStateException if a step cannot start in the drone's current state; the
   *     mission is aborted first
   */
  public void update(double dt) {
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("dt must be positive and finite but was " + dt);
    }
    if (isRunning() && drone.isCrashed()) {
      aborted = true;
    }
    if (!isRunning()) {
      return;
    }
    if (!started) {
      startCurrent();
    }
    MissionStep step = steps.get(current);
    step.execute(drone, dt);
    if (step.isComplete(drone)) {
      current++;
      started = false;
      if (isRunning()) {
        startCurrent();
      }
    }
  }

  private void startCurrent() {
    try {
      steps.get(current).start(drone);
    } catch (IllegalStateException e) {
      aborted = true;
      throw e;
    }
    started = true;
  }

  /**
   * Returns the controller that should fly the drone this step.
   *
   * @return the current step's controller, or {@link NullFlightController#INSTANCE} once the
   *     mission has ended
   */
  public FlightController getController() {
    return getCurrentStep().controller();
  }

  /**
   * Stops the mission and skips the remaining steps. Does nothing once the mission has ended.
   */
  public void abort() {
    if (isRunning()) {
      aborted = true;
    }
  }

  /**
   * Returns the step being run.
   *
   * @return the current step, or {@link NullMissionStep#INSTANCE} once the mission has ended
   */
  public MissionStep getCurrentStep() {
    return isRunning() ? steps.get(current) : NullMissionStep.INSTANCE;
  }

  /**
   * Returns whether every step has completed.
   *
   * @return {@code true} once the last step is done
   */
  public boolean isComplete() {
    return current == steps.size();
  }

  /**
   * Returns whether the mission was aborted.
   *
   * @return {@code true} after {@link #abort()}
   */
  public boolean isAborted() {
    return aborted;
  }

  private boolean isRunning() {
    return !aborted && !isComplete();
  }
}
