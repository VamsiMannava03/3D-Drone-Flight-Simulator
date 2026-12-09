package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.PhysicsEngine;
import java.util.List;

/**
 * Test helper that flies a drone through a mission the way the simulation loop will: update the
 * runner, apply its controller's command, update the drone, then step physics.
 */
final class Flight {

  static final double DT = PhysicsConstants.TIME_STEP;

  final Drone drone;
  final MissionRunner runner;
  private final PhysicsEngine physics;
  private double maxTouchdownSpeed;

  Flight(MissionStep... steps) {
    this(new DroneBuilder(DroneType.QUADCOPTER, "q1").position(new Vector3D(1, 2, 0)).build(),
        steps);
  }

  Flight(Drone drone, MissionStep... steps) {
    this.drone = drone;
    this.runner = new MissionRunner(new MissionPlan(List.of(steps)), drone);
    this.physics = new GroundContactEngine(new OwnPhysicsEngine(List.of(new Gravity())));
    physics.addBody(drone);
  }

  /** Flies until the mission ends or the time runs out, and returns the seconds flown. */
  double fly(double maxSeconds) {
    int steps = 0;
    while (!runner.isComplete() && !runner.isAborted() && steps * DT < maxSeconds) {
      tick();
      steps++;
    }
    return steps * DT;
  }

  /** Runs one simulation step, even after the mission has ended. */
  void tick() {
    runner.update(DT);
    ControlCommand command = runner.getController().decide(drone, DT);
    drone.setThrottle(command.throttle());
    drone.setThrustDirection(command.direction());
    drone.update(DT);
    double downward = -drone.getVelocity().z();
    physics.step(DT);
    if (drone.isLanded()) {
      maxTouchdownSpeed = Math.max(maxTouchdownSpeed, downward);
    }
  }

  double touchdownSpeed() {
    return maxTouchdownSpeed;
  }
}
