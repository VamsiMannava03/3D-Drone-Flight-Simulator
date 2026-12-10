package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.Atmosphere;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.LiftForce;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.physics.StepClock;
import dronesimulation.model.physics.WindField;
import java.util.ArrayList;
import java.util.List;

/**
 * Flies a {@link TestPlane} on the real engine: gravity, drag and lift in a standard atmosphere
 * with a wind, plus ground contact. Each step it asks the controller, applies the command, drains
 * the battery, steps the physics and advances the clock, the order the simulation loop uses. Like
 * a take-off mission step, it ends the take-off once the plane is 15 m up.
 */
final class PlaneFlight {

  static final double DT = PhysicsConstants.TIME_STEP;
  static final Atmosphere AIR = new StandardAtmosphere();

  /** The plane's state before a step, and what the controller decided in it. */
  record Sample(double time, Vector3D position, Vector3D velocity, ControlCommand command,
      double airspeed, double angleOfAttack, boolean active) {

    double distanceFrom(Vector3D centre) {
      return Math.hypot(position.x() - centre.x(), position.y() - centre.y());
    }

    double groundCourse() {
      return Math.atan2(velocity.y(), velocity.x());
    }
  }

  private PlaneFlight() {
  }

  /** Flies a controller for a while; the clock must be the wind's clock, if it has one. */
  static List<Sample> fly(FlightController controller, TestPlane plane, WindField wind,
      StepClock clock, double seconds) {
    return fly(controller, plane, wind, clock, seconds, true);
  }

  /** The same, optionally leaving the take-off unfinished, as if nobody ends it. */
  static List<Sample> fly(FlightController controller, TestPlane plane, WindField wind,
      StepClock clock, double seconds, boolean endTakeOff) {
    GroundContactEngine engine = new GroundContactEngine(new OwnPhysicsEngine(List.of(
        new Gravity(), new AtmosphericDrag(AIR, wind), new LiftForce(AIR, wind))));
    engine.addBody(plane);
    List<Sample> samples = new ArrayList<>();
    for (int i = 0; i < Math.round(seconds / DT); i++) {
      Vector3D position = plane.getPosition();
      Vector3D velocity = plane.getVelocity();
      ControlCommand command = controller.decide(plane, DT);
      plane.setThrottle(command.throttle());
      plane.setThrustDirection(command.direction());
      Vector3D air = velocity.subtract(wind.airVelocityAt(position));
      samples.add(new Sample(i * DT, position, velocity, command, air.magnitude(),
          angleBetween(command.direction(), air), plane.isActive()));
      plane.update(DT);
      engine.step(DT);
      clock.advance();
      if (endTakeOff && plane.isTakingOff() && plane.getPosition().z() >= 15) {
        plane.climbComplete();
      }
    }
    return samples;
  }

  /** The angle between two directions, in radians; 0 if either is zero. */
  static double angleBetween(Vector3D a, Vector3D b) {
    if (a.magnitude() == 0 || b.magnitude() == 0) {
      return 0;
    }
    return Math.atan2(a.cross(b).magnitude(), a.dot(b));
  }
}
