package dronesimulation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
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

  @Test
  public void rejectsAWindOutOfRange() {
    assertThrows(IllegalArgumentException.class,
        () -> Main.main(new String[] {"text", "--wind=99"}));
  }

  @Test
  public void rejectsAReportTimeThatIsNotPositive() {
    assertThrows(IllegalArgumentException.class,
        () -> Main.main(new String[] {"text", "--report-at=0"}));
  }

  @Test
  public void theConsoleRunEndsWithTheFlightReport() throws InterruptedException {
    PrintStream original = System.out;
    ByteArrayOutputStream printed = new ByteArrayOutputStream();
    System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
    try {
      Main.main(new String[] {"text", "--report-at=1"});
    } finally {
      System.setOut(original);
    }

    String text = printed.toString(StandardCharsets.UTF_8);
    assertTrue(text.contains("=== Flight report at 1.0"), text);
    assertTrue(text.contains("of 4 drones reached their target"), text);
  }
}
