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
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.Force;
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
    FixedWingController circle = assertInstanceOf(FixedWingController.class, goTo.controller());
    assertEquals(new Vector3D(300, 0, 20), circle.getCentre());
    assertEquals(50, circle.getRadius());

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
  public void itLandsAlongItsTrackNotItsNose() {
    plane.takeOff();
    plane.climbComplete();
    plane.setVelocity(new Vector3D(0, 14, 0));
    LandStep land = new LandStep();

    land.start(plane);

    assertEquals(new Vector3D(0, 1, 0),
        assertInstanceOf(FixedWingLandingController.class, land.controller()).getDirection());
  }

  @Test
  public void aPlaneIsDoneTakingOffOnceItIsHighEvenWhileStillClimbing() {
    TakeOffStep takeOff = new TakeOffStep(20);
    takeOff.start(plane);
    plane.setPosition(new Vector3D(100, 0, 20));
    plane.setVelocity(new Vector3D(13, 0, 3));

    takeOff.execute(plane, DT);

    assertTrue(takeOff.isComplete(plane));
  }

  @Test
  public void anAbortedPlaneCirclesAtLeastAtTheLaunchHeight() {
    MissionRunner runner = new MissionRunner(plan(new TakeOffStep(20), new LandStep()), plane);
    runner.update(DT);

    runner.abort();

    FixedWingController hold = assertInstanceOf(FixedWingController.class, runner.getController());
    assertEquals(15, hold.getCentre().z(), "not just above the ground where it was");
  }

  @Test
  public void aPlanePlanMustEndWithALanding() {
    List<Problem> problems = MissionValidator.validate(
        plan(new TakeOffStep(20), new GoToStep(new Vector3D(200, 0, 20))), plane);

    assertEquals(1, problems.size());
    assertEquals(1, problems.get(0).index());
  }

  @Test
  public void aLaunchWithTheWindBehindFailsTheMissionInsteadOfHanging() {
    StandardAtmosphere air = new StandardAtmosphere();
    ConstantWind tailwind = new ConstantWind(new Vector3D(5, 0, 0));
    MissionRunner runner = new MissionRunner(plan(new TakeOffStep(20), new LandStep()), plane);

    fly(runner, List.of(new Gravity(), new AtmosphericDrag(air, tailwind),
        new LiftForce(air, tailwind)), 3000);

    assertTrue(runner.isAborted());
    assertEquals("The launch failed: the plane is back on the ground",
        runner.getFailure().orElseThrow());
    assertFalse(plane.isTakingOff());
  }

  @Test
  public void aPlaneFliesAWholeMissionAndLandsSafely() {
    plane.attachPayload(new Payload(0.2));
    Vector3D target = new Vector3D(300, 0, 20);
    MissionRunner runner = new MissionRunner(plan(new TakeOffStep(20), new GoToStep(target),
        new DropPayloadStep(), new LandStep()), plane);
    StandardAtmosphere air = new StandardAtmosphere();

    Flown flown = fly(runner,
        List.of(new Gravity(), new AtmosphericDrag(air), new LiftForce(air)), 30_000);

    assertTrue(runner.isComplete(), "failed: " + runner.getFailure());
    assertTrue(plane.isLanded());
    assertTrue(plane.getPayload().isEmpty());
    double dropOff = Math.hypot(flown.dropped.x() - target.x(), flown.dropped.y() - target.y());
    assertTrue(Math.abs(dropOff - Planes.CIRCLE_RADIUS) < 10,
        "dropped on the circle around the target, " + dropOff + " m away");
    assertTrue(flown.fastestTouchdown < 3, "touched down at " + flown.fastestTouchdown + " m/s");
  }

  /** Where the payload was dropped and the fastest touchdown of a flight. */
  private record Flown(Vector3D dropped, double fastestTouchdown) {
  }

  /** Flies the runner's plane under the forces until the mission ends or the steps run out. */
  private Flown fly(MissionRunner runner, List<Force> forces, int maxSteps) {
    PhysicsEngine physics = new GroundContactEngine(new OwnPhysicsEngine(forces));
    physics.addBody(plane);
    Vector3D dropped = null;
    double fastestTouchdown = 0;
    for (int step = 0; step < maxSteps && !runner.isComplete() && !runner.isAborted(); step++) {
      runner.update(DT);
      if (dropped == null && plane.getPayload().isEmpty()) {
        dropped = plane.getPosition();
      }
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
    return new Flown(dropped, fastestTouchdown);
  }
}
