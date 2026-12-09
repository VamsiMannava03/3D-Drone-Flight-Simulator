package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.NullDrone;
import java.util.List;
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
  public void aStepThatCannotStartAbortsTheMission() {
    Drone idle = new DroneBuilder(DroneType.QUADCOPTER, "q").build();
    MissionRunner landing = new MissionRunner(new MissionPlan(List.of(new LandStep())), idle);
    assertThrows(IllegalStateException.class, () -> landing.update(DT));
    assertTrue(landing.isAborted());
    landing.update(DT);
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
  }
}
