package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.drones.NullDrone;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link MissionRunner}.
 */
public class MissionRunnerTest {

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
    runner.update();
    assertSame(first, runner.getCurrentStep());
    runner.update();
    assertSame(second, runner.getCurrentStep());
  }

  @Test
  public void completesAfterTheLastStep() {
    runner.update();
    runner.update();
    runner.update();
    assertTrue(runner.isComplete());
    assertSame(NullMissionStep.INSTANCE, runner.getCurrentStep());
    runner.update();
    assertEquals(1, second.executions());
  }

  @Test
  public void abortSkipsTheRemainingSteps() {
    runner.update();
    runner.abort();
    assertTrue(runner.isAborted());
    assertFalse(runner.isComplete());
    assertSame(NullMissionStep.INSTANCE, runner.getCurrentStep());
    runner.update();
    assertEquals(1, first.executions());
    assertEquals(0, second.executions());
  }

  @Test
  public void abortAfterCompletionDoesNothing() {
    MissionRunner single =
        new MissionRunner(new MissionPlan(List.of(NullMissionStep.INSTANCE)), NullDrone.INSTANCE);
    single.update();
    single.abort();
    assertTrue(single.isComplete());
    assertFalse(single.isAborted());
  }

  @Test
  public void rejectsNullArguments() {
    MissionPlan plan = new MissionPlan(List.of(first));
    assertThrows(NullPointerException.class, () -> new MissionRunner(null, NullDrone.INSTANCE));
    assertThrows(NullPointerException.class, () -> new MissionRunner(plan, null));
  }
}
