package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.control.FixedWingController;
import dronesimulation.model.control.FixedWingLandingController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.missions.MissionValidator.Problem;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.LiftForce;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.PhysicsEngine;
import dronesimulation.model.physics.StandardAtmosphere;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for missions flown by a fixed-wing drone. */
public class PlaneMissionTest {

  private static final double DT = PhysicsConstants.TIME_STEP;

  private final Drone plane = new DroneBuilder(DroneType.FIXED_WING, "p1").build();

  private static MissionPlan plan(MissionStep... steps) {
    return new MissionPlan(List.of(steps));
  }

  @Test
  public void aPlaneCannotHoverButCanDoEveryOtherStep() {
    assertFalse(new HoverStep(10).isValidFor(plane));
    assertTrue(new TakeOffStep(20).isValidFor(plane));
    assertTrue(new GoToStep(new Vector3D(100, 0, 20)).isValidFor(plane));
    assertTrue(new LandStep().isValidFor(plane));
  }

  @Test
  public void theValidatorFlagsOnlyTheHover() {
    MissionPlan plan = plan(new TakeOffStep(20), new GoToStep(new Vector3D(200, 0, 20)),
        new HoverStep(10), new LandStep());

    List<Problem> problems = MissionValidator.validate(plan, plane);

    assertEquals(1, problems.size(), "its weak motor is fine, it is launched: " + problems);
    assertEquals(2, problems.get(0).index());
    assertEquals("HoverStep: this drone cannot do this step", problems.get(0).message());
  }

  @Test
  public void eachStepFliesItWithAFixedWingController() {
    plane.attachPayload(new Payload(0.2));
    TakeOffStep takeOff = new TakeOffStep(20);
    takeOff.start(plane);
    FixedWingController climb = assertInstanceOf(FixedWingController.class, takeOff.controller());
    assertEquals(new Vector3D(0, 0, 20), climb.getCentre());

    GoToStep goTo = new GoToStep(new Vector3D(300, 0, 20));
    goTo.start(plane);
    assertEquals(new Vector3D(300, 0, 20),
        assertInstanceOf(FixedWingController.class, goTo.controller()).getCentre());

    DropPayloadStep drop = new DropPayloadStep();
    drop.start(plane);
    assertInstanceOf(FixedWingController.class, drop.controller());
  }

  @Test
  public void itLandsAheadInTheDirectionItFlies() {
    plane.takeOff();
    plane.climbComplete();
    LandStep land = new LandStep();

    land.start(plane);

    FixedWingLandingController glide =
        assertInstanceOf(FixedWingLandingController.class, land.controller());
    assertEquals(new Vector3D(FixedWingLandingController.APPROACH_DISTANCE, 0, 0),
        glide.target().orElseThrow());
    assertEquals(new Vector3D(1, 0, 0), glide.getDirection());
  }

  @Test
  public void anAbortedPlaneCirclesInsteadOfHovering() {
    MissionRunner runner = new MissionRunner(plan(new TakeOffStep(20)), plane);
    runner.update(DT);

    runner.abort();

    assertInstanceOf(FixedWingController.class, runner.getController());
  }

  @Test
  public void aPlaneFliesAWholeMissionAndLandsSafely() {
    plane.attachPayload(new Payload(0.2));
    MissionRunner runner = new MissionRunner(plan(new TakeOffStep(20),
        new GoToStep(new Vector3D(300, 0, 20)), new DropPayloadStep(), new LandStep()), plane);
    StandardAtmosphere air = new StandardAtmosphere();
    PhysicsEngine physics = new GroundContactEngine(new OwnPhysicsEngine(
        List.of(new Gravity(), new AtmosphericDrag(air), new LiftForce(air))));
    physics.addBody(plane);
    double fastestTouchdown = 0;

    for (int step = 0; step < 30_000 && !runner.isComplete() && !runner.isAborted(); step++) {
      runner.update(DT);
      ControlCommand command = runner.getController().decide(plane, DT);
      plane.setThrottle(command.throttle());
      plane.setThrustDirection(command.direction());
      plane.update(DT);
      double downward = -plane.getVelocity().z();
      physics.step(DT);
      if (plane.isLanded()) {
        fastestTouchdown = Math.max(fastestTouchdown, downward);
      }
    }

    assertTrue(runner.isComplete(), "failed: " + runner.getFailure());
    assertTrue(plane.isLanded());
    assertTrue(plane.getPayload().isEmpty());
    assertTrue(fastestTouchdown < 3, "touched down at " + fastestTouchdown + " m/s");
  }
}
