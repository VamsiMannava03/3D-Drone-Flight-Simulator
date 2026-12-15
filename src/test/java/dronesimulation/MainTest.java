package dronesimulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.DemoScenario;
import dronesimulation.controller.ReturnHome;
import dronesimulation.model.physics.StepClock;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import dronesimulation.controller.Wind;
import dronesimulation.model.physics.Compass;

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
  public void rejectsAWindOutOfRange() {
    assertRejected("--wind", "--wind=99");
    assertRejected("--wind", "--wind=-1");
    assertRejected("--wind", "--wind=calm");
  }

  @Test
  public void rejectsAReportTimeThatIsNotPositive() {
    assertRejected("--report-at", "--report-at=0");
    assertRejected("--report-at", "--report-at=Infinity");
  }

  @Test
  public void hasDefaults() {
    Main.Options options = parse();
    assertFalse(options.text());
    assertEquals(DemoScenario.DEFAULT_SEED, options.seed());
    assertNull(options.screenshot());
    assertEquals(8, options.screenshotAt());
    assertEquals(Main.DEFAULT_REPORT_AT, options.reportAt());
    assertEquals(DemoScenario.DEFAULT_WIND, options.wind());
    assertTrue(Main.Options.parse(new String[0], true).text(), "no screen means console mode");
  }

  @Test
  public void readsEveryOption() {
    Main.Options options = parse("text", "--seed=-7", "--screenshot=out/a.png",
        "--screenshot-at=0", "--report-at=30", "--wind=0");
    assertTrue(options.text());
    assertEquals(-7, options.seed());
    assertEquals(Path.of("out/a.png"), options.screenshot());
    assertEquals(0, options.screenshotAt());
    assertEquals(30, options.reportAt());
    assertEquals(0, options.wind().speed());
    assertFalse(Main.Options.parse(new String[] {"gui"}, true).text());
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
    assertTrue(text.contains("of 5 drones reached their target"), text);
  }

  @Test
  public void startsOnADemonstrationWithItsOwnSeedAndWind() {
    Main.Options options = parse("--demo=2");
    assertEquals(2, options.demo());
    assertEquals(dronesimulation.controller.Demonstrations.ALL.get(1),
        options.demonstration());
    assertEquals(options.demonstration().wind(), options.wind());
    assertEquals(options.demonstration().seed(), options.seed());
    assertEquals(0, parse().demo());
  }

  @Test
  public void aSeedOrWindGivenWithADemonstrationIsKept() {
    Main.Options options = parse("--demo=2", "--wind=12", "--seed=7");
    assertEquals(12, options.wind().speed());
    assertEquals(7, options.seed());
  }

  @Test
  public void rejectsADemonstrationThatDoesNotExist() {
    int count = dronesimulation.controller.Demonstrations.ALL.size();
    for (String bad : new String[] {"0", String.valueOf(count + 1), "1.5", "two"}) {
      IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(
          IllegalArgumentException.class, () -> parse("--demo=" + bad));
      assertTrue(e.getMessage().contains("--demo"), e.getMessage());
    }
    org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
        () -> parse().demonstration());
  }

  @Test
  public void theUseCaseWindCanBeGivenOnTheCommandLine() {
    Main.Options options = parse("--wind=5", "--wind-from=west", "--gusts=light");
    assertEquals(new Wind(5, Compass.WEST, Wind.Gusts.LIGHT), options.wind());
  }

  @Test
  public void aDirectionGivenWithADemonstrationKeepsItsSpeedAndGusts() {
    Main.Options options = parse("--demo=3", "--wind-from=north-east");
    assertEquals(options.demonstration().wind().withFrom(Compass.NORTH_EAST), options.wind());
  }

  @Test
  public void gustsGivenWithADemonstrationKeepItsSpeedAndDirection() {
    Main.Options options = parse("--demo=3", "--gusts=strong");
    assertEquals(options.demonstration().wind().withGusts(Wind.Gusts.STRONG), options.wind());
  }

  @Test
  public void rejectsAnUnknownDirectionNamingTheOption() {
    IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> parse("--wind-from=up"));
    assertTrue(e.getMessage().startsWith("--wind-from"), e.getMessage());
  }

  @Test
  public void rejectsUnknownGustsNamingTheOption() {
    IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> parse("--gusts=gale"));
    assertTrue(e.getMessage().startsWith("--gusts"), e.getMessage());
  }

  @Test
  public void withoutTheOptionTheScenarioKeepsItsOwnReturnHome() {
    assertNull(parse("--demo=2").returnHome());
    assertTrue(parse("--demo=2").factory().apply(new StepClock()).returnHomeHeight() > 0);
    assertEquals(0, parse("--demo=1").factory().apply(new StepClock()).returnHomeHeight(), 0);
  }

  @Test
  public void returnHomeCanBeSwitchedOnOrOff() {
    assertEquals(Boolean.FALSE, parse("--return-home=off").returnHome());
    assertEquals(Boolean.TRUE, parse("--return-home=ON").returnHome());
    assertEquals(0, parse("--demo=2", "--return-home=off").factory().apply(new StepClock())
        .returnHomeHeight(), 0);
    assertEquals(ReturnHome.DEFAULT_HEIGHT, parse("--demo=1", "--return-home=on").factory()
        .apply(new StepClock()).returnHomeHeight(), 0);
  }

  @Test
  public void rejectsAReturnHomeThatIsNeitherOnNorOff() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> parse("--return-home=yes"));
    assertTrue(e.getMessage().startsWith("--return-home"), e.getMessage());
  }

  @Test
  public void theParcelCanBeWeighed() {
    assertNull(parse("--demo=2").parcel());
    assertEquals(1.2, parse("--demo=2", "--parcel=1.2").parcel());
    assertThrows(IllegalArgumentException.class, () -> parse("--parcel=0"));
    assertThrows(IllegalArgumentException.class, () -> parse("--parcel=99"));
    assertThrows(IllegalArgumentException.class, () -> parse("--parcel=heavy"));
    // a parcel too heavy for the drone still builds: the drone refuses it in flight
    assertEquals(1, parse("--demo=2", "--parcel=2").factory().apply(new StepClock()).pilots()
        .size());
    assertEquals(1, parse("--demo=2").factory().apply(new StepClock()).pilots().size());
  }
}
