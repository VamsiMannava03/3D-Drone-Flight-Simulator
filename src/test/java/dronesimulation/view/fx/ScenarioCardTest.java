package dronesimulation.view.fx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.Wind;
import org.junit.jupiter.api.Test;

/** Tests for the notes {@link ScenarioCard} shows under the seed. */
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
}
