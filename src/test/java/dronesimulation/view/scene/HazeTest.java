package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests for {@link Haze}. */
public class HazeTest {

  @Test
  public void theTownIsClearAndTheEdgeIsHazy() {
    assertEquals(0, Haze.step(0, 0));
    assertEquals(0, Haze.step(400, 400));
    assertEquals(Haze.steps() - 1, Haze.step(2900, 2900));
    assertEquals(0x123456, Haze.at(0x123456, 10, -20));
  }

  @Test
  public void stepsGrowWithDistanceInEveryDirection() {
    int last = 0;
    for (double r = 0; r < 4000; r += 50) {
      int step = Haze.step(-r * 0.6, r * 0.8);
      assertTrue(step >= last, "at " + r + " m");
      assertEquals(step, Haze.step(r, 0));
      last = step;
    }
  }

  @Test
  public void hazeMovesAColourTowardsTheSky() {
    int far = Haze.apply(0x000000, Haze.steps() - 1);
    int near = Haze.apply(0x000000, 1);
    assertTrue((far & 0xFF) > (near & 0xFF) && (near & 0xFF) > 0);
    assertTrue((far & 0xFF) < (Haze.COLOUR & 0xFF), "never all the way to the sky");
    assertEquals(Haze.COLOUR, Haze.apply(Haze.COLOUR, 3));
  }

  @Test
  public void stepsOutOfRangeAreClamped() {
    assertEquals(0x406080, Haze.apply(0x406080, -1));
    assertEquals(Haze.apply(0x406080, Haze.steps() - 1), Haze.apply(0x406080, 99));
  }
}
