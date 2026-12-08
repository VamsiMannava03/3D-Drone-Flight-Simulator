package dronesimulation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Main}.
 */
public class MainTest {

  @Test
  public void rejectsAnUnknownArgument() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> Main.main(new String[] {"--fly-to-the-moon"}));
    assertTrue(e.getMessage().contains("--fly-to-the-moon"));
  }

  @Test
  public void rejectsASeedThatIsNotANumber() {
    assertThrows(NumberFormatException.class, () -> Main.main(new String[] {"--seed=abc"}));
  }
}
