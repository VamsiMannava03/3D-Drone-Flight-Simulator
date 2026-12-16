package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.NullDrone;
import dronesimulation.model.drones.Payload;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link MissionRunner}.
 */
public class MissionRunnerTest {

  private static final double DT = 0.01;

  private final CountingStep first = new CountingStep(2);
  private final CountingStep second = new CountingStep(1);
  private final MissionRunner runner =
      new MissionRunner(new MissionPlan(List.of(first, second)), NullDrone.INSTANCE);

  @Test
  public void startsAtTheFirstStep() {
    assertSame(first, runner.getCurrentStep());
    assertFalse(runner.isComplete());
    assertFalse(runner.isAborted());
  }

  @Test
  public void staysOnAStepUntilItCompletes() {
    runner.update(DT);
    assertSame(first, runner.getCurrentStep());
    runner.update(DT);
    assertSame(second, runner.getCurrentStep());
  }

  @Test
  public void completesAfterTheLastStep() {
    runner.update(DT);
    runner.update(DT);
    runner.update(DT);
    assertTrue(runner.isComplete());
    assertSame(NullMissionStep.INSTANCE, runner.getCurrentStep());
    runner.update(DT);
    assertEquals(1, second.executions());
  }

  @Test
  public void abortSkipsTheRemainingSteps() {
    runner.update(DT);
    runner.abort();
    assertTrue(runner.isAborted());
    assertFalse(runner.isComplete());
    assertSame(NullMissionStep.INSTANCE, runner.getCurrentStep());
    runner.update(DT);
    assertEquals(1, first.executions());
    assertEquals(0, second.executions());
  }

  @Test
  public void abortAfterCompletionDoesNothing() {
    MissionRunner single =
        new MissionRunner(new MissionPlan(List.of(NullMissionStep.INSTANCE)), NullDrone.INSTANCE);
    single.update(DT);
    single.abort();
    assertTrue(single.isComplete());
    assertFalse(single.isAborted());
  }

  @Test
  public void startsEachStepOnceAndTheNextAsSoonAsOneCompletes() {
    runner.update(DT);
    assertEquals(1, first.starts());
    assertEquals(0, second.starts());
    runner.update(DT);
    assertEquals(1, first.starts());
    assertEquals(1, second.starts());
    assertEquals(0, second.executions());
  }

  @Test
  public void givesTheCurrentStepsController() {
    assertSame(first.controller(), runner.getController());
    runner.update(DT);
    runner.update(DT);
    assertSame(second.controller(), runner.getController());
    runner.update(DT);
    assertSame(NullFlightController.INSTANCE, runner.getController());
  }

  @Test
  public void aStepThatCannotStartAbortsWithAReason() {
    Drone idle = new DroneBuilder(DroneType.QUADCOPTER, "q").build();
    MissionRunner landing = new MissionRunner(new MissionPlan(List.of(new LandStep())), idle);
    landing.update(DT);
    assertTrue(landing.isAborted());
    assertEquals("LandStep could not start: Cannot land while IDLE",
        landing.getFailure().orElseThrow());
    landing.update(DT);
  }

  @Test
  public void namesAnonymousStepsInFailures() {
    MissionStep broken = new CountingStep(1) {
      @Override
      public void start(Drone d) {
        throw new IllegalStateException("nope");
      }
    };
    MissionRunner r = new MissionRunner(new MissionPlan(List.of(broken)), NullDrone.INSTANCE);
    r.update(DT);
    assertEquals(broken.getClass().getName() + " could not start: nope",
        r.getFailure().orElseThrow());
  }

  @Test
  public void holdsPositionAfterAnAbort() {
    runner.update(DT);
    runner.abort();
    assertInstanceOf(HoverController.class, runner.getController());
    assertEquals(Optional.of(NullDrone.INSTANCE.getPosition()),
        runner.getController().target());
    assertTrue(runner.getFailure().isEmpty());
  }

  @Test
  public void divertStartsTheNewPlanOnTheNextUpdate() {
    runner.update(DT);
    runner.abort();
    CountingStep home = new CountingStep(1);
    runner.divert(new MissionPlan(List.of(home)));
    assertFalse(runner.isAborted());
    assertSame(home, runner.getCurrentStep());
    assertEquals(1, home.starts(), "started at once, so its controller is ready");
    assertSame(home.controller(), runner.getController());
    runner.update(DT);
    assertEquals(1, home.starts());
    assertTrue(runner.isComplete());
    assertThrows(NullPointerException.class, () -> runner.divert(null));
  }

  @Test
  public void aDetourRunsFirstThenTheMissionPicksUpAtTheStepItWasOn() {
    runner.update(DT); // first is half done
    CountingStep detour = new CountingStep(1);

    assertTrue(runner.detour(detour));

    assertSame(detour, runner.getCurrentStep());
    assertEquals(1, detour.starts(), "started at once, so its controller is ready");
    runner.update(DT);
    assertSame(first, runner.getCurrentStep(), "back to the step it was on");
    assertEquals(2, first.starts(), "which starts again");
    runner.update(DT);
    assertSame(second, runner.getCurrentStep());
    runner.update(DT);
    assertTrue(runner.isComplete());
  }

  @Test
  public void aDetourFliesTheMissionTheRouteGivesBack() {
    CountingStep detour = new CountingStep(1);

    assertTrue(runner.detour(detour, rest -> {
      assertEquals(List.of(detour, first, second), rest.steps(), "the detour, then the mission");
      return new MissionPlan(List.of(detour, second));
    }));

    assertSame(detour, runner.getCurrentStep());
    runner.update(DT);
    assertSame(second, runner.getCurrentStep(), "the route left the first step out");
    runner.update(DT);
    assertTrue(runner.isComplete());
    assertThrows(NullPointerException.class, () -> runner.detour(detour, null));
  }

  @Test
  public void aDetourLeavesOutTakeOffsBeforeTheNextLanding() {
    MissionRunner fromTheGround = new MissionRunner(
        new MissionPlan(List.of(new TakeOffStep(10), second, new LandStep(), new TakeOffStep(5))),
        NullDrone.INSTANCE);

    assertTrue(fromTheGround.detour(new CountingStep(1)));
    fromTheGround.update(DT);

    assertSame(second, fromTheGround.getCurrentStep(), "the drone is already flying");
    fromTheGround.update(DT);
    assertInstanceOf(LandStep.class, fromTheGround.getCurrentStep());
  }

  @Test
  public void aMissionThatHasEndedTakesNoDetour() {
    runner.abort();
    assertFalse(runner.detour(new CountingStep(1)));
    assertTrue(runner.isAborted());

    MissionRunner done =
        new MissionRunner(new MissionPlan(List.of(new CountingStep(1))), NullDrone.INSTANCE);
    done.update(DT);
    assertFalse(done.detour(new CountingStep(1)));
    assertTrue(done.isComplete());
    assertThrows(NullPointerException.class, () -> done.detour(null));
  }

  @Test
  public void aDetourJustAfterAPayloadWasDroppedDoesNotDropItAgain() {
    Drone carrier = new DroneBuilder(DroneType.QUADCOPTER, "d1").build();
    carrier.attachPayload(new Payload(0.5));
    MissionRunner delivery = new MissionRunner(
        new MissionPlan(List.of(new CountingStep(1), new DropPayloadStep(), second)), carrier);
    delivery.update(DT); // the first step completes and the drop starts: the parcel is gone

    delivery.detour(new CountingStep(1));
    delivery.update(DT);

    assertFalse(delivery.isAborted(), String.valueOf(delivery.getFailure()));
  }

  @Test
  public void rejectsAnInvalidTimeStep() {
    assertThrows(IllegalArgumentException.class, () -> runner.update(0));
    assertThrows(IllegalArgumentException.class, () -> runner.update(Double.NaN));
  }

  @Test
  public void rejectsNullArguments() {
    MissionPlan plan = new MissionPlan(List.of(first));
    assertThrows(NullPointerException.class, () -> new MissionRunner(null, NullDrone.INSTANCE));
    assertThrows(NullPointerException.class, () -> new MissionRunner(plan, null));
    assertThrows(NullPointerException.class,
        () -> new MissionRunner(plan, NullDrone.INSTANCE, null));
  }

  @Test
  public void aStepThatCannotStartIsNeverRun() {
    CountingStep broken = new CountingStep(1) {
      @Override
      public void start(Drone drone) {
        throw new IllegalStateException("no");
      }
    };
    MissionRunner failing = new MissionRunner(new MissionPlan(List.of(broken)), NullDrone.INSTANCE);
    failing.update(DT);
    assertEquals(0, broken.executions());
  }

  @Test
  public void aDetourJustAfterAPayloadWasDroppedGoesOnToTheStepAfterTheDrop() {
    Drone carrier = new DroneBuilder(DroneType.QUADCOPTER, "d1").build();
    carrier.attachPayload(new Payload(0.5));
    CountingStep before = new CountingStep(1);
    MissionRunner delivery = new MissionRunner(
        new MissionPlan(List.of(before, new DropPayloadStep(), second)), carrier);
    delivery.update(DT); // the first step completes and the drop starts: the parcel is gone

    delivery.detour(new CountingStep(1));
    delivery.update(DT);

    assertSame(second, delivery.getCurrentStep());
  }
}
