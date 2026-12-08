package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.physics.WindField;
import java.util.ArrayList;
import java.util.List;

/**
 * Flies a {@link TestDrone} with a controller on the real physics engine (gravity and drag in a
 * standard atmosphere), the way the simulation loop will: decide, apply the command, step.
 */
final class ClosedLoop {

  static final double DT = PhysicsConstants.TIME_STEP;

  /** The state after one step, and the command that produced it. */
  record Sample(double time, Vector3D position, Vector3D velocity, ControlCommand command) {

    double distanceTo(Vector3D target) {
      return target.subtract(position).magnitude();
    }

    double horizontalSpeed() {
      return Math.hypot(velocity.x(), velocity.y());
    }

    double tiltDegrees() {
      Vector3D d = command.direction();
      return Math.toDegrees(Math.atan2(Math.hypot(d.x(), d.y()), d.z()));
    }
  }

  private ClosedLoop() {
  }

  static List<Sample> fly(FlightController controller, TestDrone drone, WindField wind,
      double seconds) {
    OwnPhysicsEngine engine = new OwnPhysicsEngine(
        List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere(), wind)));
    engine.addBody(drone);
    List<Sample> samples = new ArrayList<>();
    int steps = (int) Math.round(seconds / DT);
    for (int i = 1; i <= steps; i++) {
      ControlCommand command = controller.decide(drone, DT);
      drone.setThrottle(command.throttle());
      drone.setThrustDirection(command.direction());
      engine.step(DT);
      samples.add(new Sample(i * DT, drone.getPosition(), drone.getVelocity(), command));
    }
    return samples;
  }

  /** The time of the last sample farther than {@code tolerance} from the target, or 0. */
  static double settleTime(List<Sample> samples, Vector3D target, double tolerance) {
    double last = 0;
    for (Sample sample : samples) {
      if (sample.distanceTo(target) > tolerance) {
        last = sample.time();
      }
    }
    return last;
  }
}
