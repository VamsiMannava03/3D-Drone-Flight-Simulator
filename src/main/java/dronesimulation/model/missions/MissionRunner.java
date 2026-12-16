package dronesimulation.model.missions;

import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.NullEventPublisher;
import dronesimulation.model.events.SimulationEventType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Runs one mission plan on one drone, one step at a time.
 *
 * <p>Each simulation step, the loop calls {@link #update(double)}, which executes the current step
 * once, and then flies the drone with {@link #getController()}. When that step reports it is
 * complete, the runner moves on to the next. The mission ends when the last step completes or when
 * it is aborted. After an abort the drone holds its position until {@link #divert(MissionPlan)}
 * gives it a new plan, for example to fly home on low battery. A take-off cut short by either is
 * ended, so the drone counts as flying and lands normally.
 *
 * <p>The runner works on its own copies of the plan's steps, so one plan can be flown by several
 * drones at once.
 *
 * <p>It reports each completed step, and the completed mission, to its {@link EventPublisher}.
 */
public final class MissionRunner {

  private final Drone drone;
  private List<MissionStep> steps;
  private int current;
  private boolean aborted;
  private boolean started;
  private FlightController hold = NullFlightController.INSTANCE;
  private String failure;
  private EventPublisher events = NullEventPublisher.INSTANCE;
  private final AirData air;

  /**
   * Creates a runner that starts at the first step.
   *
   * @param plan the mission to run, not {@code null}
   * @param drone the drone that flies it, not {@code null}
   * @throws NullPointerException if either argument is {@code null}
   */
  public MissionRunner(MissionPlan plan, Drone drone) {
    this(plan, drone, AirData.CALM);
  }

  /**
   * Creates a runner that starts at the first step and tells the steps the air the drone flies
   * in, so a plane's controllers know the wind. Pass the same atmosphere and wind the physics
   * uses.
   *
   * @param plan the mission to run, not {@code null}
   * @param drone the drone that flies it, not {@code null}
   * @param air the atmosphere and wind, not {@code null}
   * @throws NullPointerException if any argument is {@code null}
   */
  public MissionRunner(MissionPlan plan, Drone drone, AirData air) {
    this.drone = Objects.requireNonNull(drone, "drone must not be null");
    this.air = Objects.requireNonNull(air, "air must not be null");
    load(plan);
  }

  /**
   * Runs the current step for one simulation step. Call it before {@link #getController()} each
   * step, even while the drone is inactive, since starting a take-off is done here. When a step
   * completes, the next one is started at once, so its controller is ready. The mission is
   * aborted if the drone has crashed, if a plane's launch has failed, or if a step cannot start;
   * see {@link #getFailure()}. Does
   * nothing once the mission has ended.
   *
   * @param dt the time step in seconds, positive and finite
   * @throws IllegalArgumentException if {@code dt} is not positive and finite
   */
  public void update(double dt) {
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("dt must be positive and finite but was " + dt);
    }
    if (isRunning() && drone.isCrashed()) {
      fail("The drone crashed");
    }
    if (isRunning() && Planes.launchFailed(drone)) {
      fail("The launch failed: the plane is back on the ground");
    }
    if (!isRunning() || (!started && !startCurrent())) {
      return;
    }
    MissionStep step = steps.get(current);
    step.execute(drone, dt);
    if (step.isComplete(drone)) {
      if (step instanceof PickUpPayloadStep pickUp && !loaded(pickUp)) {
        return;
      }
      events.publish(SimulationEventType.MISSION_STEP_DONE, drone.getId(), nameOf(step));
      current++;
      started = false;
      if (isComplete()) {
        events.publish(SimulationEventType.MISSION_COMPLETE, drone.getId(), "");
      } else {
        startCurrent();
      }
    }
  }

  /**
   * Returns the controller that should fly the drone this step.
   *
   * @return the current step's controller; after an abort, one that holds the drone where it
   *     stopped; or {@link NullFlightController#INSTANCE} once the mission is complete
   */
  public FlightController getController() {
    if (aborted) {
      return hold;
    }
    return getCurrentStep().controller();
  }

  /**
   * Stops the mission and skips the remaining steps. The drone then holds its position, and a
   * take-off in progress is ended. Does nothing once the mission has ended.
   */
  public void abort() {
    if (isRunning()) {
      aborted = true;
      hold = Planes.holdAt(drone, drone.getPosition(), air);
      endTakeOff();
    }
  }

  /**
   * Replaces the mission with a new one and starts its first step at once, so
   * {@link #getController()} flies the new plan straight away. Use it to send the drone somewhere
   * else without a gap in control. A take-off in progress is ended first. If the first step cannot
   * start, the new mission is aborted; see {@link #getFailure()}.
   *
   * @param plan the new mission, not {@code null}
   * @throws NullPointerException if the plan is {@code null}
   */
  public void divert(MissionPlan plan) {
    load(plan);
    endTakeOff();
    startCurrent();
  }

  /**
   * Sends the drone on a detour and then back to its mission: the given step is run first, and
   * then the step the drone was on and every step after it, so the mission picks up where it left
   * off. The step it was on starts again from the beginning (a hover waits its full time again),
   * unless it is already done, as a payload drop is as soon as it starts.
   * The drone is flying once the detour starts, so take-offs before the mission's next landing are
   * left out. A take-off in progress is ended first, as with {@link #divert(MissionPlan)}.
   *
   * @param first the step to run before the rest of the mission, not {@code null}
   * @return {@code true} if the detour was taken, {@code false} if the mission has already ended
   *     (completed or aborted), so there is nothing to go back to
   * @throws NullPointerException if the step is {@code null}
   */
  public boolean detour(MissionStep first) {
    return detour(first, UnaryOperator.identity());
  }

  /**
   * Sends the drone on a detour and then back to its mission, as {@link #detour(MissionStep)}
   * does, letting the caller change the mission flown after the detour first: the engine uses it
   * to route the rest of the mission round no-fly zones from where the detour ends.
   *
   * @param first the step to run before the rest of the mission, not {@code null}
   * @param route turns the detour and the rest of the mission into the mission to fly, not
   *     {@code null}
   * @return {@code true} if the detour was taken, {@code false} if the mission has already ended
   * @throws NullPointerException if the step or the route is {@code null}
   */
  public boolean detour(MissionStep first, UnaryOperator<MissionPlan> route) {
    Objects.requireNonNull(first, "first must not be null");
    Objects.requireNonNull(route, "route must not be null");
    if (!isRunning()) {
      return false;
    }
    List<MissionStep> next = new ArrayList<>();
    next.add(first);
    // a step that is already done (a drop happens as it starts) is not done again
    int from = started && steps.get(current).isComplete(drone) ? current + 1 : current;
    boolean landed = false;
    for (MissionStep step : steps.subList(from, steps.size())) {
      landed |= step instanceof LandStep;
      if (landed || !(step instanceof TakeOffStep)) {
        next.add(step);
      }
    }
    divert(Objects.requireNonNull(route.apply(new MissionPlan(next)), "route gave no mission"));
    return true;
  }

  private void endTakeOff() {
    if (drone.isTakingOff()) {
      drone.climbComplete();
    }
  }

  /**
   * Sets where the runner reports completed steps and missions.
   *
   * @param events where to report events, not {@code null}; by default nothing is reported
   * @throws NullPointerException if events is {@code null}
   */
  public void setEvents(EventPublisher events) {
    this.events = Objects.requireNonNull(events, "events must not be null");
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
   * @return {@code true} after {@link #abort()}, a crash, or a step that could not start
   */
  public boolean isAborted() {
    return aborted;
  }

  /**
   * Returns why the mission stopped early, if it did.
   *
   * @return the reason the drone crashed or a step could not start, or empty
   */
  public Optional<String> getFailure() {
    return Optional.ofNullable(failure);
  }

  private void load(MissionPlan plan) {
    Objects.requireNonNull(plan, "plan must not be null");
    steps = plan.steps().stream().map(MissionStep::copy).toList();
    current = 0;
    aborted = false;
    started = false;
    hold = NullFlightController.INSTANCE;
    failure = null;
  }

  private boolean startCurrent() {
    try {
      steps.get(current).start(drone, air);
    } catch (RuntimeException e) {
      fail(nameOf(steps.get(current)) + " could not start: " + e.getMessage());
      return false;
    }
    started = true;
    return true;
  }

  /**
   * Reports a pickup: the payload loaded, or refused. A refusal flies the step's plan for it
   * instead of the rest of the mission, or ends the mission where the drone stands.
   */
  private boolean loaded(PickUpPayloadStep pickUp) {
    Optional<String> refusal = pickUp.getRefusal();
    if (refusal.isPresent()) {
      events.publish(SimulationEventType.PAYLOAD_REFUSED, drone.getId(), refusal.get());
      if (pickUp.getIfRefused().isEmpty()) {
        fail("The drone refused the payload: " + refusal.get());
      } else {
        divert(new MissionPlan(pickUp.getIfRefused()));
      }
      return false;
    }
    events.publish(SimulationEventType.PAYLOAD_PICKED_UP, drone.getId(),
        String.format(Locale.ROOT, "%.1f kg", pickUp.getPayload().mass()));
    return true;
  }

  private static String nameOf(MissionStep step) {
    Class<?> type = step.getClass();
    return type.getSimpleName().isEmpty() ? type.getName() : type.getSimpleName();
  }

  private void fail(String reason) {
    abort();
    failure = reason;
  }

  private boolean isRunning() {
    return !aborted && !isComplete();
  }
}
