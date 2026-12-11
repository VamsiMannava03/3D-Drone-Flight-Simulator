package dronesimulation.view.fx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests for the note {@link ScenarioCard} shows under the seed. */
public class ScenarioCardTest {

  @Test
  public void saysTheSeedNeedsAWindInCalmAir() {
    assertTrue(ScenarioCard.seedNote(0).contains("calm air has none"));
  }

  @Test
  public void saysWhatTheSeedDoesInAnyWind() {
    for (ScenarioCard.Wind preset : ScenarioCard.WINDS) {
      if (preset.speed() > 0) {
        assertTrue(ScenarioCard.seedNote(preset.speed()).contains("different flight"),
            preset.name());
      }
    }
  }
}
