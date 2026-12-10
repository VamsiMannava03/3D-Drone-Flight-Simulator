package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dronesimulation.model.engine.DroneReport;
import dronesimulation.model.engine.FlightReport;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link OutcomeLines}. */
public class OutcomeLinesTest {

  private static final DroneReport HOVERING =
      new DroneReport("q1", "FLYING", 18.4, 15.02, 60, true, "");
  private static final DroneReport CRASHED =
      new DroneReport("q3", "CRASHED", 40, 10.1, 33.46, false, "hit Tower A");

  @Test
  public void tellsHowEachFlightEnded() {
    assertEquals("Reached target, still flying", OutcomeLines.outcome(HOVERING));
    assertEquals("Crashed: hit Tower A", OutcomeLines.outcome(CRASHED));
    assertEquals("Reached target, landed",
        OutcomeLines.outcome(new DroneReport("a", "LANDED", 1, 1, 1, true, "")));
    assertEquals("Landed",
        OutcomeLines.outcome(new DroneReport("a", "LANDED", 1, 1, 1, false, "")));
    assertEquals("Still flying",
        OutcomeLines.outcome(new DroneReport("a", "FLYING", 1, 1, 1, false, "")));
    assertEquals("Never took off",
        OutcomeLines.outcome(new DroneReport("a", "IDLE", 0, 0, 0, false, "")));
  }

  @Test
  public void aRowFollowsTheColumns() {
    assertEquals(List.of("q1", "Reached target, still flying", "18 m", "15.0 m", "60.0 s"),
        OutcomeLines.row(HOVERING));
    assertEquals(OutcomeLines.COLUMNS.size(), OutcomeLines.row(CRASHED).size());
  }

  @Test
  public void theTitleSaysWhenEveryDroneIsDown() {
    assertEquals("Flight report at 60.00 s",
        OutcomeLines.title(new FlightReport(60, List.of(HOVERING), false)));
    assertEquals("Flight report at 33.46 s (all drones down)",
        OutcomeLines.title(new FlightReport(33.46, List.of(CRASHED), true)));
  }

  @Test
  public void theConsoleTextHasATitleAHeadlineAndOneLinePerDrone() {
    List<String> lines =
        OutcomeLines.text(new FlightReport(60, List.of(HOVERING, CRASHED), false));

    assertEquals(4, lines.size());
    assertEquals("=== Flight report at 60.00 s ===", lines.get(0));
    assertEquals("1 of 2 drones reached their target, 1 crashed, 58 m flown in all",
        lines.get(1));
    assertEquals(true, lines.get(3).startsWith("q3    Crashed: hit Tower A"));
  }
}
