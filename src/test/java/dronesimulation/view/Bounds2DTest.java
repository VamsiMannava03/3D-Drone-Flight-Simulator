package dronesimulation.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Tests for {@link Bounds2D}. */
public class Bounds2DTest {

  private static final double EPS = 1e-9;

  @Test
  public void rejectsAMinimumAboveItsMaximum() {
    assertThrows(IllegalArgumentException.class, () -> new Bounds2D(2, 1, 0, 0));
    assertThrows(IllegalArgumentException.class, () -> new Bounds2D(0, 0, 2, 1));
  }

  @Test
  public void growsToCoverEveryPoint() {
    Bounds2D bounds = Bounds2D.around(1, 2).include(-3, 5).include(4, -1);
    assertEquals(new Bounds2D(-3, 4, -1, 5), bounds);
  }

  @Test
  public void padsAboutTheCentreAndWidensTinyBounds() {
    Bounds2D padded = new Bounds2D(0, 10, 0, 0).padded(4, 0.1);
    assertEquals(-1, padded.minH(), EPS);
    assertEquals(11, padded.maxH(), EPS);
    assertEquals(-2.4, padded.minV(), EPS);
    assertEquals(2.4, padded.maxV(), EPS);
  }

  @Test
  public void raisesTheBottomToTheFloorKeepingTheSpan() {
    Bounds2D bounds = new Bounds2D(0, 1, -3, 7);
    assertEquals(new Bounds2D(0, 1, 0, 10), bounds.withFloor(0));
    assertSame(bounds, bounds.withFloor(-5));
  }

  @Test
  public void picksNiceGridSteps() {
    assertEquals(1, Bounds2D.niceStep(10, 10), EPS);
    assertEquals(2, Bounds2D.niceStep(25, 10), EPS);
    assertEquals(5, Bounds2D.niceStep(50, 10), EPS);
    assertEquals(10, Bounds2D.niceStep(80, 10), EPS);
    assertEquals(0.02, Bounds2D.niceStep(0.2, 10), EPS);
  }

  @Test
  public void niceStepRejectsAnEmptySpanOrNoLines() {
    assertThrows(IllegalArgumentException.class, () -> Bounds2D.niceStep(0, 10));
    assertThrows(IllegalArgumentException.class, () -> Bounds2D.niceStep(Double.NaN, 10));
    assertThrows(IllegalArgumentException.class, () -> Bounds2D.niceStep(10, 0));
  }
}
