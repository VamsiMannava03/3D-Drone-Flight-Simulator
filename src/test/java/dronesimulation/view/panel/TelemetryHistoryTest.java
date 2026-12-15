package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link TelemetryHistory}. */
public class TelemetryHistoryTest {

  private static WorldSnapshot at(double time, double z, String... ids) {
    List<DroneSnapshot> drones = java.util.Arrays.stream(ids)
        .map(id -> new DroneSnapshot(id, "Quadcopter", "FLYING", true, false, new Vector3D(0, 0, z),
            new Vector3D(3, 4, 0), Vector3D.UP, 0.5, 1, 0.3, 1.5, Vector3D.ZERO, null))
        .toList();
    return new WorldSnapshot(time, 0, false, 1, drones, List.of());
  }

  @Test
  public void keepsASampleEveryTenthOfASecond() {
    TelemetryHistory history = new TelemetryHistory();
    for (int i = 0; i <= 100; i++) {
      history.add(at(i * 0.01, i, "q1"));
    }

    List<TelemetryHistory.Sample> q1 = history.of("q1");
    assertEquals(11, q1.size());
    assertEquals(new TelemetryHistory.Sample(0.5, 50, 5), q1.get(5));
  }

  @Test
  public void forgetsWhatIsOlderThanTheWindow() {
    TelemetryHistory history = new TelemetryHistory();
    for (int i = 0; i <= 400; i++) {
      history.add(at(i * 0.1, 10, "q1"));
    }

    List<TelemetryHistory.Sample> q1 = history.of("q1");
    assertTrue(q1.get(0).time() >= 40 - TelemetryHistory.WINDOW - 1e-9);
    assertEquals(40, q1.get(q1.size() - 1).time(), 1e-9);
  }

  @Test
  public void goingBackDropsTheLaterSamples() {
    TelemetryHistory history = new TelemetryHistory();
    for (int i = 0; i <= 50; i++) {
      history.add(at(i * 0.1, 10, "q1"));
    }

    history.add(at(2.05, 3, "q1"));

    List<TelemetryHistory.Sample> q1 = history.of("q1");
    assertEquals(2.05, q1.get(q1.size() - 1).time(), 1e-9);
    assertEquals(3, q1.get(q1.size() - 1).altitude());
    assertEquals(22, q1.size());
  }

  @Test
  public void dronesThatLeaveAreForgotten() {
    TelemetryHistory history = new TelemetryHistory();
    history.add(at(0, 1, "a", "b"));
    history.add(at(0.1, 1, "b"));

    assertEquals(List.of("b"), history.drones());
    assertEquals(List.of(), history.of("a"));
  }

  @Test
  public void heightNeverGoesBelowTheGround() {
    TelemetryHistory history = new TelemetryHistory();
    history.add(at(0, -0.001, "q1"));

    assertEquals(0, history.of("q1").get(0).altitude());
  }

  @Test
  public void theSameMomentTwiceIsSampledOnce() {
    TelemetryHistory history = new TelemetryHistory();
    history.add(at(1, 10, "q1"));
    history.add(at(1, 10, "q1"));
    assertEquals(1, history.of("q1").size());
  }

  @Test
  public void aSampleExactlyAWindowOldIsKept() {
    TelemetryHistory history = new TelemetryHistory();
    history.add(at(0, 10, "q1"));
    history.add(at(TelemetryHistory.WINDOW, 10, "q1"));
    assertEquals(0, history.of("q1").get(0).time());
  }
}
