package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Payload}.
 */
public class PayloadTest {

  @Test
  public void keepsItsMass() {
    assertEquals(0.5, new Payload(0.5).mass(), 0);
  }

  @Test
  public void rejectsInvalidMass() {
    assertThrows(IllegalArgumentException.class, () -> new Payload(0));
    assertThrows(IllegalArgumentException.class, () -> new Payload(-1));
    assertThrows(IllegalArgumentException.class, () -> new Payload(Double.NaN));
  }
}
