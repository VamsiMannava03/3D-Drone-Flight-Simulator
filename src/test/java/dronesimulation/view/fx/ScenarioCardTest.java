package dronesimulation.view.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.Wind;
import org.junit.jupiter.api.Test;

/** Tests for the notes {@link ScenarioCard} shows under the seed and the parcel. */
public class ScenarioCardTest {

  @Test
  public void saysTheSeedNeedsGustsInASteadyWind() {
    assertTrue(ScenarioCard.seedNote(Wind.CALM.withSpeed(8)).contains("a steady wind has none"));
  }

  @Test
  public void saysWhatTheSeedDoesWhenThereAreGusts() {
    assertTrue(ScenarioCard.seedNote(Wind.CALM.withGusts(Wind.Gusts.LIGHT))
        .contains("different flight"));
  }

  @Test
  public void saysASeedMustBeAWholeNumberAndWhichIsKept() {
    assertTrue(ScenarioCard.badSeedNote(42).endsWith("it is still 42."));
  }

  @Test
  public void theParcelNoteSaysHowMuchTheDroneCanCarry() {
    assertEquals("The drone can fly with up to 0.95 kg. A heavier parcel needs more throttle and"
        + " drains the battery sooner.", ScenarioCard.parcelNote(0.5, 0.946));
    assertEquals("The drone can fly with up to 0.95 kg. A heavier parcel needs more throttle and"
        + " drains the battery sooner.", ScenarioCard.parcelNote(0.946, 0.946));
  }

  @Test
  public void theParcelNoteWarnsWhenItIsTooHeavy() {
    assertEquals("Too heavy: the drone can fly with at most 0.95 kg, so it will leave this parcel"
        + " at the shop and fly home empty.", ScenarioCard.parcelNote(1.5, 0.946));
  }
}
