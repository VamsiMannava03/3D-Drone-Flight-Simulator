package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link MissionPlan}.
 */
public class MissionPlanTest {

  private static final MissionStep STEP = NullMissionStep.INSTANCE;

  @Test
  public void keepsStepsInOrder() {
    MissionStep other = new CountingStep(1);
    assertEquals(List.of(STEP, other), new MissionPlan(List.of(STEP, other)).steps());
  }

  @Test
  public void copiesTheSteps() {
    List<MissionStep> steps = new ArrayList<>(List.of(STEP));
    MissionPlan plan = new MissionPlan(steps);
    steps.add(STEP);
    assertEquals(1, plan.steps().size());
    assertThrows(UnsupportedOperationException.class, () -> plan.steps().add(STEP));
  }

  @Test
  public void rejectsInvalidSteps() {
    assertThrows(NullPointerException.class, () -> new MissionPlan(null));
    assertThrows(NullPointerException.class, () -> new MissionPlan(Arrays.asList(STEP, null)));
    assertThrows(IllegalArgumentException.class, () -> new MissionPlan(List.of()));
  }
}
