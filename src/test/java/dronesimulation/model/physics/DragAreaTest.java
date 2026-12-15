package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link DragArea}.
 */
public class DragAreaTest {

  @Test
  public void storesHorizontalAndVertical() {
    DragArea flat = new DragArea(0.03, 0.09);

    assertEquals(0.03, flat.horizontal(), 0);
    assertEquals(0.09, flat.vertical(), 0);
  }

  @Test
  public void uniformUsesTheSameValueBothWays() {
    DragArea sphere = DragArea.uniform(0.05);

    assertEquals(0.05, sphere.horizontal(), 0);
    assertEquals(0.05, sphere.vertical(), 0);
    assertEquals(new DragArea(0.05, 0.05), sphere);
  }

  @Test
  public void noneIsZeroBothWays() {
    assertEquals(0, DragArea.NONE.horizontal(), 0);
    assertEquals(0, DragArea.NONE.vertical(), 0);
  }

  @Test
  public void rejectsNegativeValues() {
    assertThrows(IllegalArgumentException.class, () -> new DragArea(-0.01, 0.09));
    assertThrows(IllegalArgumentException.class, () -> new DragArea(0.03, -0.01));
    assertThrows(IllegalArgumentException.class, () -> DragArea.uniform(-1));
  }

  @Test
  public void rejectsValuesThatAreNotFinite() {
    assertThrows(IllegalArgumentException.class, () -> new DragArea(Double.NaN, 0.09));
    assertThrows(IllegalArgumentException.class,
        () -> new DragArea(0.03, Double.POSITIVE_INFINITY));
  }

  @Test
  public void aBodyWithNoDragAreaIsAllowed() {
    assertEquals(0, new DragArea(0, 0).horizontal());
  }
}
