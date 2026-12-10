package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests for {@link PixelSky}. */
public class PixelSkyTest {

  private static final int TOP = PixelSky.BANDS[PixelSky.BANDS.length - 1];

  @Test
  public void theSkyIsLightAtTheHorizonAndDeepOverhead() {
    // the deepest blue starts 90 rows above the horizon, so a horizon at 110 puts it on top
    int[] sky = PixelSky.paint(8, 100, 110);
    for (int x = 0; x < 8; x++) {
      assertEquals(0xFF000000 | TOP, sky[x], "top row");
      assertEquals(0xFF000000 | Haze.COLOUR, sky[99 * 8 + x], "row at the horizon");
    }
  }

  @Test
  public void belowTheHorizonIsHaze() {
    int[] sky = PixelSky.paint(4, 10, -50);
    for (int pixel : sky) {
      assertEquals(0xFF000000 | Haze.COLOUR, pixel);
    }
    int[] low = PixelSky.paint(4, 10, 2);
    assertEquals(0xFF000000 | Haze.COLOUR, low[9 * 4]);
  }

  @Test
  public void betweenTwoBandsThePixelsMixBothColours() {
    Set<Integer> seen = new HashSet<>();
    for (int y = 0; y < 4; y++) {
      for (int x = 0; x < 4; x++) {
        seen.add(PixelSky.colourAt(1.0, x, y));
      }
    }
    assertEquals(Set.of(PixelSky.BANDS[0], PixelSky.BANDS[1]), seen);
  }

  @Test
  public void aWholeBandIsOneColour() {
    for (int y = 0; y < 4; y++) {
      for (int x = 0; x < 4; x++) {
        assertEquals(PixelSky.BANDS[2], PixelSky.colourAt(2.5, x, y));
      }
    }
  }

  @Test
  public void theSkyGetsDeeperGoingUp() {
    int[] sky = PixelSky.paint(1, 50, 50);
    int last = -1;
    for (int y = 49; y >= 0; y--) {
      int band = indexOf(sky[y] & 0xFFFFFF);
      assertTrue(band >= 0, "a sky colour");
      assertTrue(band >= last - 1, "never more than one band back, at row " + y);
      last = Math.max(last, band);
    }
    assertEquals(PixelSky.BANDS.length - 1, last);
  }

  @Test
  public void anEmptyImageIsRefused() {
    assertThrows(IllegalArgumentException.class, () -> PixelSky.paint(0, 10, 5));
    assertThrows(IllegalArgumentException.class, () -> PixelSky.smooth(0, 5));
  }

  @Test
  public void theSmoothSkyBlendsEvenlyBetweenBands() {
    assertEquals(PixelSky.BANDS[0], PixelSky.blend(-3));
    assertEquals(PixelSky.BANDS[1], PixelSky.blend(1));
    assertEquals(TOP, PixelSky.blend(99));
    int half = PixelSky.blend(0.5);
    int a = PixelSky.BANDS[0];
    int b = PixelSky.BANDS[1];
    assertEquals((((a >> 16) & 0xFF) + ((b >> 16) & 0xFF)) / 2.0, (half >> 16) & 0xFF, 0.5);
  }

  @Test
  public void theSmoothSkyRunsFromHazeUpToDeepBlue() {
    int[] sky = PixelSky.smooth(100, 110);
    assertEquals(0xFF000000 | TOP, sky[0]);
    assertEquals(0xFF000000 | PixelSky.blend(11 / 90.0 * 4), sky[99]);
    int[] low = PixelSky.smooth(10, -5);
    assertEquals(0xFF000000 | Haze.COLOUR, low[9]);
  }

  private static int indexOf(int rgb) {
    for (int i = 0; i < PixelSky.BANDS.length; i++) {
      if (PixelSky.BANDS[i] == rgb) {
        return i;
      }
    }
    return -1;
  }
}
