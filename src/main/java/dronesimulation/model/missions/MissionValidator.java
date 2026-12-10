package dronesimulation.model.missions;

import dronesimulation.model.drones.Drone;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Checks a mission against a drone before it flies (FR11).
 *
 * <p>Each step is checked with {@link MissionStep#isValidFor(Drone)}, and the plan is walked in
 * order from the drone's current state: the drone must be in the air before it can fly anywhere,
 * must land before taking off again, cannot take off with an empty battery, and can drop its
 * payload only once. The drone's weight is followed through the plan, so a take-off after a drop
 * is checked without the payload. A crashed drone can fly nothing, and one that is landing must
 * finish first.
 */
public final class MissionValidator {

  private MissionValidator() {
    // static methods only
  }

  /**
   * A step that cannot be flown.
   *
   * @param index the step's position in the plan, from 0
   * @param message why it cannot be flown
   */
  public record Problem(int index, String message) {
  }

  /**
   * Finds the steps of a plan the drone cannot fly.
   *
   * @param plan the mission, not {@code null}
   * @param drone the drone that will fly it, not {@code null}
   * @return the problems in step order; empty if the plan is valid
   * @throws NullPointerException if either argument is {@code null}
   */
  public static List<Problem> validate(MissionPlan plan, Drone drone) {
    Objects.requireNonNull(plan, "plan must not be null");
    Objects.requireNonNull(drone, "drone must not be null");
    List<Problem> problems = new ArrayList<>();
    if (drone.isCrashed()) {
      problems.add(new Problem(0, "The drone has crashed"));
      return problems;
    }
    if ("LANDING".equals(drone.getState().name())) {
      problems.add(new Problem(0, "The drone is landing"));
      return problems;
    }
    boolean airborne = drone.isActive();
    boolean payloadDropped = drone.getPayload().isEmpty();
    double weight = drone.getMass() * PhysicsConstants.GRAVITY;
    List<MissionStep> steps = plan.steps();
    for (int i = 0; i < steps.size(); i++) {
      MissionStep step = steps.get(i);
      String name = step.getClass().getSimpleName();
      if (step instanceof TakeOffStep) {
        if (airborne) {
          problems.add(new Problem(i, name + ": the drone is already in the air"));
        } else if (drone.getBatteryLevel() <= 0) {
          problems.add(new Problem(i, name + ": the battery is empty"));
        }
        airborne = true;
      } else if (!airborne) {
        problems.add(new Problem(i, name + ": the drone must take off first"));
      } else if (step instanceof LandStep) {
        airborne = false;
      }
      if (step instanceof DropPayloadStep) {
        if (payloadDropped) {
          problems.add(new Problem(i, name + ": the drone has no payload to drop"));
        } else {
          weight -= drone.getPayload().orElseThrow().mass() * PhysicsConstants.GRAVITY;
        }
        payloadDropped = true;
      } else if (step instanceof TakeOffStep) {
        if (!Planes.isPlane(drone) && weight >= drone.getMaxThrust()) {
          problems.add(new Problem(i, String.format(Locale.ROOT,
              "%s: the drone is too heavy to lift: it needs more than %.1f N of thrust, has %.1f N",
              name, weight, drone.getMaxThrust())));
        }
      } else if (!step.isValidFor(drone)) {
        problems.add(new Problem(i, name + ": this drone cannot do this step"));
      }
    }
    int last = steps.size() - 1;
    if (Planes.isPlane(drone) && !(steps.get(last) instanceof LandStep)) {
      problems.add(new Problem(last,
          "A fixed-wing drone must end with a LandStep: it cannot stop in the air"));
    }
    return problems;
  }
}
