package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionFile;
import dronesimulation.model.missions.MissionPlan;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link MissionDraft}. */
public class MissionDraftTest {

  private final MissionDraft draft = new MissionDraft();

  private List<String> lines() {
    return draft.steps().stream().map(MissionDraft::describe).toList();
  }

  @Test
  public void buildsTheUseCaseMissionStepByStep() {
    draft.add("takeoff", "15");
    draft.add("goto", "10 0 15");
    draft.add("goto", " 20 5 15 ");
    draft.add("drop", "");
    draft.add("hover", "10");
    draft.add("land", "");

    assertEquals(List.of("takeoff 15.0", "goto 10.0 0.0 15.0", "goto 20.0 5.0 15.0", "drop",
        "hover 10.0", "land"), lines());
    assertEquals(MissionFile.format(MissionFile.parse(
        "takeoff 15\ngoto 10 0 15\ngoto 20 5 15\ndrop\nhover 10\nland")),
        MissionFile.format(draft.toPlan()));
  }

  @Test
  public void saysWhyAStepIsNotValid() {
    assertEquals("'goto' needs 3 number(s) but has 1",
        assertThrows(IllegalArgumentException.class, () -> draft.add("goto", "5")).getMessage());
    assertEquals("'ten' is not a number",
        assertThrows(IllegalArgumentException.class, () -> draft.add("hover", "ten"))
            .getMessage());
    assertThrows(IllegalArgumentException.class, () -> draft.add("takeoff", "-5"));
    assertThrows(IllegalArgumentException.class, () -> draft.add("fly", "1"));
    assertThrows(IllegalArgumentException.class, () -> draft.add("land", "# hi"));
    assertThrows(IllegalArgumentException.class, () -> draft.add("takeoff", "5\nland"));
    assertThrows(NullPointerException.class, () -> draft.add(null, ""));
    assertThrows(NullPointerException.class, () -> draft.add("land", null));
    assertTrue(draft.isEmpty(), "nothing is added when it fails");
  }

  @Test
  public void movesAndRemovesSteps() {
    draft.add("takeoff", "5");
    draft.add("hover", "1");
    draft.add("land", "");

    draft.moveUp(2);
    assertEquals(List.of("takeoff 5.0", "land", "hover 1.0"), lines());
    draft.moveDown(1);
    assertEquals(List.of("takeoff 5.0", "hover 1.0", "land"), lines());
    draft.moveUp(0);
    draft.moveDown(2);
    assertEquals(List.of("takeoff 5.0", "hover 1.0", "land"), lines(), "the ends stay put");
    draft.remove(1);
    assertEquals(List.of("takeoff 5.0", "land"), lines());

    assertThrows(IndexOutOfBoundsException.class, () -> draft.moveUp(2));
    assertThrows(IndexOutOfBoundsException.class, () -> draft.moveDown(-1));
    assertThrows(IndexOutOfBoundsException.class, () -> draft.remove(5));
  }

  @Test
  public void loadsAndClearsAPlan() {
    draft.add("takeoff", "5");
    draft.load(new MissionPlan(List.of(new HoverStep(2), new LandStep())));
    assertEquals(List.of("hover 2.0", "land"), lines());

    draft.clear();
    assertTrue(draft.isEmpty());
    assertThrows(IllegalStateException.class, draft::toPlan);
    assertThrows(NullPointerException.class, () -> draft.load(null));
  }

  @Test
  public void tellsListenersAboutEveryChange() {
    List<String> heard = new ArrayList<>();
    draft.onChange(() -> heard.add(String.valueOf(draft.steps().size())));

    draft.add("takeoff", "5");
    draft.add("land", "");
    draft.moveUp(1);
    draft.moveUp(0); // no change, no call
    draft.moveDown(0);
    draft.remove(0);
    draft.load(new MissionPlan(List.of(new LandStep())));
    draft.clear();

    assertEquals(List.of("1", "2", "2", "2", "1", "1", "0"), heard);
    assertThrows(NullPointerException.class, () -> draft.onChange(null));
  }

  @Test
  public void stepsCannotBeChangedFromOutside() {
    draft.add("land", "");
    assertThrows(UnsupportedOperationException.class, () -> draft.steps().clear());
    assertFalse(draft.isEmpty());
  }

  @Test
  public void hintsWhatEachKindTakes() {
    assertEquals(List.of("altitude (m)", "x y z (m)", "seconds", "", ""),
        MissionDraft.KINDS.stream().map(MissionDraft::hint).toList());
    assertThrows(IllegalArgumentException.class, () -> MissionDraft.hint("fly"));
  }
}
