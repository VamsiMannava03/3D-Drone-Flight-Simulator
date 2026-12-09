package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Tests for {@link DronePalette}. */
public class DronePaletteTest {

  @Test
  public void givesColoursInOrderAndKeepsThem() {
    DronePalette palette = new DronePalette();
    assertEquals(DronePalette.COLOURS.get(0), palette.colourOf("a"));
    assertEquals(DronePalette.COLOURS.get(1), palette.colourOf("b"));
    assertEquals(DronePalette.COLOURS.get(0), palette.colourOf("a"));
  }

  @Test
  public void wrapsAroundWhenItRunsOutOfColours() {
    DronePalette palette = new DronePalette();
    for (int i = 0; i < DronePalette.COLOURS.size(); i++) {
      palette.colourOf("d" + i);
    }
    assertEquals(DronePalette.COLOURS.get(0), palette.colourOf("one more"));
  }

  @Test
  public void clearStartsOver() {
    DronePalette palette = new DronePalette();
    palette.colourOf("a");
    palette.clear();
    assertEquals(DronePalette.COLOURS.get(0), palette.colourOf("b"));
  }
}
