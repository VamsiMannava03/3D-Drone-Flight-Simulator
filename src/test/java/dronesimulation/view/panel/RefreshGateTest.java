package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link RefreshGate}. */
public class RefreshGateTest {

  private static final long MS = 1_000_000L;

  private static WorldSnapshot at(double time, boolean paused, int events) {
    List<FlightEvent> list = new ArrayList<>();
    for (int i = 0; i < events; i++) {
      list.add(new FlightEvent(time, "q1", FlightEvent.Kind.TAKE_OFF, ""));
    }
    return new WorldSnapshot(time, 0, paused, 1, List.of(), List.of(), list);
  }

  @Test
  public void theFirstSnapshotIsAlwaysDrawn() {
    assertTrue(new RefreshGate().due(at(0, false, 0), 0));
  }

  @Test
  public void aRunningSimulationIsRedrawnAtMostTenTimesASecond() {
    RefreshGate gate = new RefreshGate();
    assertTrue(gate.due(at(0, false, 0), 0));
    assertFalse(gate.due(at(0.02, false, 0), 16 * MS));
    assertFalse(gate.due(at(0.09, false, 0), 99 * MS));
    assertTrue(gate.due(at(0.10, false, 0), 100 * MS));
    assertFalse(gate.due(at(0.12, false, 0), 116 * MS));
  }

  @Test
  public void aNewEventIsShownAtOnce() {
    RefreshGate gate = new RefreshGate();
    gate.due(at(0, false, 0), 0);
    assertTrue(gate.due(at(0.02, false, 1), 16 * MS));
    assertFalse(gate.due(at(0.04, false, 1), 32 * MS));
  }

  @Test
  public void goingBackIsShownAtOnce() {
    RefreshGate gate = new RefreshGate();
    gate.due(at(10, false, 0), 0);
    assertTrue(gate.due(at(0, false, 0), 16 * MS));
  }

  @Test
  public void pausingResumingAndSteppingArePromptButAStillPauseIsNotRedrawn() {
    RefreshGate gate = new RefreshGate();
    gate.due(at(5, false, 0), 0);
    assertTrue(gate.due(at(5, true, 0), 16 * MS), "paused");
    assertFalse(gate.due(at(5, true, 0), 32 * MS), "nothing changed");
    assertTrue(gate.due(at(5.01, true, 0), 48 * MS), "one step");
    assertTrue(gate.due(at(5.01, false, 0), 64 * MS), "resumed");
  }
}
