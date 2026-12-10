package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.control.FixedWingController;
import dronesimulation.model.control.FixedWingGains;
import dronesimulation.model.control.FixedWingLandingController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.FixedWing;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.missions.MissionValidator.Problem;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.Force;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.GustyWind;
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
  public void aStrongWindWidensTheCircle() {
    Vector3D centre = new Vector3D(0, 0, 20);
    assertEquals(Planes.CIRCLE_RADIUS, Planes.circleRadius(centre, AirData.CALM), "calm air");
    AirData light = new AirData(new StandardAtmosphere(), new ConstantWind(new Vector3D(3, 4, 0)));
    assertEquals(Planes.CIRCLE_RADIUS, Planes.circleRadius(centre, light), "5 m/s still fits");
    AirData strong = new AirData(new StandardAtmosphere(), new ConstantWind(new Vector3D(0, 8, 2)));
    // (15 + 8)^2 / g at a 45 degree bank, 15 percent more: the vertical wind does not count
    assertEquals(1.15 * 23 * 23 / PhysicsConstants.GRAVITY, Planes.circleRadius(centre, strong),
        1e-9);
    AirData gusty = new AirData(new StandardAtmosphere(),
        new GustyWind(new Vector3D(3, 4, 0), 1.5, 0.5, 2, 42, () -> 0));
    // 5 m/s and twice 1.5 m/s of gusts: 8 m/s whichever way the gust blows right now
    assertEquals(1.15 * 23 * 23 / PhysicsConstants.GRAVITY, Planes.circleRadius(centre, gusty),
        1e-9);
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
  public void everyPlaneControllerGetsTheAir() {
    // in a crosswind a controller that knows the wind gives a different command than a blind one
    AirData air = new AirData(new StandardAtmosphere(), new ConstantWind(new Vector3D(0, 6, 0)));
    plane.attachPayload(new Payload(0.2));
    plane.takeOff();
    plane.climbComplete();
    plane.setPosition(new Vector3D(0, 0, 20));
    plane.setVelocity(new Vector3D(15, 0, 0));
    plane.setThrustDirection(new Vector3D(1, 0, 0));

    DropPayloadStep drop = new DropPayloadStep();
    drop.start(plane, air);
    Vector3D centre = new Vector3D(0, 0, 20);
    FixedWingController knowing = new FixedWingController(centre,
        Planes.circleRadius(centre, air), FixedWingGains.DEFAULT, air);
    assertEquals(knowing.decide(plane, DT), drop.controller().decide(plane, DT), "the drop hold");
    assertNotEquals(new FixedWingController(centre, Planes.circleRadius(centre, air))
        .decide(plane, DT), knowing.decide(plane, DT), "the wind changes the command");

    LandStep land = new LandStep();
    land.start(plane, air);
    FixedWingLandingController glide = new FixedWingLandingController(
        new Vector3D(FixedWingLandingController.APPROACH_DISTANCE, 0, 20), new Vector3D(1, 0, 0),
        FixedWingGains.DEFAULT, air);
    assertEquals(glide.decide(plane, DT), land.controller().decide(plane, DT), "the landing");

    Drone other = new DroneBuilder(DroneType.FIXED_WING, "p2").build();
    MissionRunner runner = new MissionRunner(plan(new TakeOffStep(20), new LandStep()), other, air);
    runner.update(DT);
    runner.abort();
    Vector3D holdAt = new Vector3D(other.getPosition().x(), other.getPosition().y(), 15);
    FixedWingController hold = new FixedWingController(holdAt, Planes.circleRadius(holdAt, air),
        FixedWingGains.DEFAULT, air);
    assertEquals(hold.decide(other, DT), runner.getController().decide(other, DT),
        "the abort hold");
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
  public void withTheRealWindItLaunchesIntoTheWindAndFliesTheMission() {
    StandardAtmosphere air = new StandardAtmosphere();
    ConstantWind tailwind = new ConstantWind(new Vector3D(5, 0, 0));
    // its nose points east, with the wind: the catapult is turned to face west, into it
    MissionRunner runner = new MissionRunner(plan(new TakeOffStep(20),
        new GoToStep(new Vector3D(-300, 0, 20)), new LandStep()), plane,
        new AirData(air, tailwind));

    runner.update(DT);
    assertEquals(-FixedWing.LAUNCH_SPEED, plane.getVelocity().x(), 1e-9, "launched west");
    Flown flown = fly(runner, List.of(new Gravity(), new AtmosphericDrag(air, tailwind),
        new LiftForce(air, tailwind)), 30_000);

    assertTrue(runner.isComplete(), "failed: " + runner.getFailure());
    assertTrue(plane.isLanded());
    assertTrue(flown.fastestTouchdown < 3, "touched down at " + flown.fastestTouchdown + " m/s");
  }

  @Test
  public void inACrosswindOnlyTheRealWindGetsItThere() {
    StandardAtmosphere air = new StandardAtmosphere();
    ConstantWind crosswind = new ConstantWind(new Vector3D(0, 3, 0));
    List<Force> forces = List.of(new Gravity(), new AtmosphericDrag(air, crosswind),
        new LiftForce(air, crosswind));
    MissionPlan mission = plan(new TakeOffStep(20), new GoToStep(new Vector3D(300, 0, 20)),
        new LandStep());

    MissionRunner blind = new MissionRunner(mission, plane);
    fly(blind, forces, 30_000);
    assertFalse(blind.isComplete() && blind.getFailure().isEmpty(), "without air data");

    Drone second = new DroneBuilder(DroneType.FIXED_WING, "p2").build();
    MissionRunner informed = new MissionRunner(mission, second, new AirData(air, crosswind));
    fly(informed, second, forces, 30_000);
    assertTrue(informed.isComplete(), "failed: " + informed.getFailure());
    assertTrue(second.isLanded());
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
    return fly(runner, plane, forces, maxSteps);
  }

  /** Flies the runner's drone under the forces until the mission ends or the steps run out. */
  private static Flown fly(MissionRunner runner, Drone plane, List<Force> forces, int maxSteps) {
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
