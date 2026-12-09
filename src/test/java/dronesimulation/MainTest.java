package dronesimulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.DemoScenario;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Main}.
 */
public class MainTest {

  private static Main.Options parse(String... args) {
    return Main.Options.parse(args, false);
  }

  private static void assertRejected(String option, String arg) {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parse(arg));
    assertTrue(e.getMessage().contains(option), e.getMessage());
  }

  @Test
  public void rejectsAnUnknownArgument() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> Main.main(new String[] {"--fly-to-the-moon"}));
    assertTrue(e.getMessage().contains("--fly-to-the-moon"));
  }

  @Test
  public void rejectsASeedThatIsNotANumber() {
    assertRejected("--seed", "--seed=abc");
    assertRejected("--seed", "--seed=1.5");
    assertThrows(IllegalArgumentException.class, () -> Main.main(new String[] {"--seed=abc"}));
  }

  @Test
  public void rejectsAScreenshotTimeThatIsNotAFiniteTimeFromZero() {
    for (String bad : new String[] {"abc", "-1", "NaN", "Infinity", ""}) {
      assertRejected("--screenshot-at", "--screenshot-at=" + bad);
    }
  }

  @Test
  public void rejectsAScreenshotWithNoFile() {
    assertRejected("--screenshot", "--screenshot=");
    assertRejected("--screenshot", "--screenshot=  ");
  }

  @Test
  public void hasDefaults() {
    Main.Options options = parse();
    assertFalse(options.text());
    assertEquals(DemoScenario.DEFAULT_SEED, options.seed());
    assertNull(options.screenshot());
    assertEquals(8, options.screenshotAt());
    assertTrue(Main.Options.parse(new String[0], true).text(), "no screen means console mode");
  }

  @Test
  public void readsEveryOption() {
    Main.Options options = parse("text", "--seed=-7", "--screenshot=out/a.png",
        "--screenshot-at=0");
    assertTrue(options.text());
    assertEquals(-7, options.seed());
    assertEquals(Path.of("out/a.png"), options.screenshot());
    assertEquals(0, options.screenshotAt());
    assertFalse(Main.Options.parse(new String[] {"gui"}, true).text());
  }
}
