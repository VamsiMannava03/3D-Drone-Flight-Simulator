package dronesimulation.view.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.view.panel.MissionDraft;
import org.junit.jupiter.api.Test;

/** Tests for the plain-words helpers of {@link MissionEditorCard}. */
public class MissionEditorCardTest {

  @Test
  public void readsNumbersSeparatedByCommasOrBrackets() {
    assertEquals("10 -10 15", MissionEditorCard.numbersOf("10, -10, 15"));
    assertEquals("10 10 15", MissionEditorCard.numbersOf("(10,10,15)"));
    assertEquals("1.5 2 3", MissionEditorCard.numbersOf(" [1.5; 2 ;3] "));
    assertEquals("12", MissionEditorCard.numbersOf("12"));
    assertEquals("", MissionEditorCard.numbersOf("  "));
  }

  @Test
  public void numbersWithCommasMakeAStep() {
    MissionDraft draft = new MissionDraft();
    draft.add("goto", MissionEditorCard.numbersOf("10, -10, 15"));
    assertEquals("goto 10.0 -10.0 15.0", MissionDraft.describe(draft.steps().get(0)));
  }

  @Test
  public void advisesHowAMissionMustStart() {
    assertTrue(MissionEditorCard.advice("FLYING").contains("start with goto"));
    assertTrue(MissionEditorCard.advice("TAKING_OFF").contains("start with goto"));
    assertTrue(MissionEditorCard.advice("LANDED").contains("start with takeoff"));
    assertTrue(MissionEditorCard.advice("IDLE").contains("start with takeoff"));
    assertTrue(MissionEditorCard.advice("CRASHED").contains("cannot fly"));
    assertTrue(MissionEditorCard.advice("LANDING").contains("wait"));
    assertEquals("", MissionEditorCard.advice(null));
  }

  @Test
  public void explainsTheValidatorsProblemsInPlainWords() {
    assertTrue(MissionEditorCard.explain("TakeOffStep: the drone is already in the air")
        .contains("remove this takeoff"));
    assertTrue(MissionEditorCard.explain("GoToStep: the drone must take off first")
        .contains("add a takeoff"));
    assertTrue(MissionEditorCard.explain("DropPayloadStep: the drone has no payload to drop")
        .contains("no payload"));
    assertEquals("The drone has crashed", MissionEditorCard.explain("The drone has crashed"));
  }

  @Test
  public void saysWhyFlyIsOff() {
    assertEquals("", MissionEditorCard.whyNoFly("q3", 0, 0));
    assertEquals("", MissionEditorCard.whyNoFly("u1", 5, 0));
    assertTrue(MissionEditorCard.whyNoFly(null, 2, 0).contains("pick the drone"));
    assertTrue(MissionEditorCard.whyNoFly("q3", 5, 2).contains("q3 cannot fly the steps"));
    assertTrue(MissionEditorCard.whyNoFly("q3", 5, 1).contains("the step marked"));
  }
}
