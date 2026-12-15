package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.FlightEvent.Kind;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.panel.MissionSummary.DroneOutcome;
import dronesimulation.view.panel.MissionSummary.Goal;
import dronesimulation.view.panel.MissionSummary.ParcelFate;
import dronesimulation.view.panel.MissionSummary.Verdict;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link MissionSummary}. */
public class MissionSummaryTest {

  private static DroneSnapshot drone(String id, boolean crashed, double battery, double payload) {
    return new DroneSnapshot(id, "Quadcopter", crashed ? "CRASHED" : "LANDED", false, crashed,
        Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO, 0, battery, 0.3, 1.5, Vector3D.ZERO, null,
        "", 30, 5, payload);
  }

  private static FlightEvent event(String id, Kind kind) {
    return new FlightEvent(1, id, kind, "");
  }

  private static WorldSnapshot snapshot(List<DroneSnapshot> drones, List<FlightEvent> events) {
    return new WorldSnapshot(90, 9000, true, 1, drones, List.of(), events);
  }

  @Test
  public void everyGoalMetIsASuccess() {
    MissionSummary summary = MissionSummary.of(snapshot(List.of(), List.of()),
        List.of("take off", "just watch", "land"), Arrays.asList(true, null, true));
    assertEquals(Verdict.SUCCESS, summary.verdict());
    assertEquals("MISSION SUCCESS", summary.verdict().headline());
    assertEquals("Every goal was met.", summary.reason());
    assertEquals(List.of(new Goal("take off", true), new Goal("land", true)), summary.goals(),
        "a step that cannot be checked is no goal");
  }

  @Test
  public void aMissedGoalFailsTheMissionAndIsNamed() {
    MissionSummary summary = MissionSummary.of(snapshot(List.of(), List.of()),
        List.of("take off", "drop the parcel", "land"), List.of(true, false, false));
    assertEquals(Verdict.FAILED, summary.verdict());
    assertEquals("MISSION FAILED", summary.verdict().headline());
    assertEquals("Missed: drop the parcel", summary.reason());
    assertFalse(summary.goals().get(2).met());
  }

  @Test
  public void aRunWithNothingToCheckIsOpen() {
    MissionSummary summary = MissionSummary.of(snapshot(List.of(), List.of()),
        List.of("fly about"), Arrays.asList((Boolean) null));
    assertEquals(Verdict.OPEN, summary.verdict());
    assertEquals("RUN OVER", summary.verdict().headline());
    assertTrue(summary.goals().isEmpty());
  }

  @Test
  public void eachDroneTellsItsParcelHomeBatteryCrashAndZones() {
    List<FlightEvent> events = List.of(
        event("d1", Kind.PAYLOAD_PICKED_UP), event("d1", Kind.PAYLOAD_DROPPED),
        event("d1", Kind.LOW_BATTERY), event("d1", Kind.RETURN_HOME),
        event("d2", Kind.PAYLOAD_REFUSED), event("d2", Kind.ZONE_ENTERED),
        event("d2", Kind.ZONE_EXITED), event("d2", Kind.ZONE_ENTERED),
        event("d3", Kind.PAYLOAD_PICKED_UP));
    MissionSummary summary = MissionSummary.of(snapshot(List.of(
        drone("d1", false, 0.124, 0), drone("d2", true, 0.6, 0), drone("d3", false, 0.5, 0.5),
        drone("d4", false, 0.9, 0.3), drone("d5", false, -0.1, 0)), events), List.of(),
        List.of());
    List<DroneOutcome> drones = summary.drones();
    assertEquals(new DroneOutcome("d1", ParcelFate.DELIVERED, true, 0.124, false, 0),
        drones.get(0));
    assertEquals(new DroneOutcome("d2", ParcelFate.REFUSED, false, 0.6, true, 2), drones.get(1));
    assertEquals(ParcelFate.CARRIED, drones.get(2).parcel());
    assertEquals(ParcelFate.CARRIED, drones.get(3).parcel(), "it set off loaded");
    assertEquals(ParcelFate.NONE, drones.get(4).parcel());
    assertEquals(List.of("d1", "delivered", "yes", "12 %", "no", "never"), drones.get(0).row());
    assertEquals(List.of("d2", "refused", "no", "60 %", "yes", "2×"), drones.get(1).row());
    assertEquals(List.of("d5", "—", "no", "0 %", "no", "never"), drones.get(4).row());
    assertEquals(MissionSummary.COLUMNS.size(), drones.get(0).row().size());
    assertEquals("still aboard", ParcelFate.CARRIED.text());
  }

  @Test
  public void rejectsMismatchedOrMissingParts() {
    WorldSnapshot empty = snapshot(List.of(), List.of());
    assertThrows(IllegalArgumentException.class,
        () -> MissionSummary.of(empty, List.of("a"), List.of()));
    assertThrows(NullPointerException.class, () -> MissionSummary.of(null, List.of(), List.of()));
    assertThrows(NullPointerException.class,
        () -> new MissionSummary(null, "", List.of(), List.of()));
    assertThrows(NullPointerException.class,
        () -> new MissionSummary(Verdict.OPEN, null, List.of(), List.of()));
    assertThrows(NullPointerException.class, () -> new Goal(null, true));
    assertThrows(NullPointerException.class,
        () -> new DroneOutcome(null, ParcelFate.NONE, false, 1, false, 0));
    assertThrows(NullPointerException.class,
        () -> new DroneOutcome("d1", null, false, 1, false, 0));
  }
}
