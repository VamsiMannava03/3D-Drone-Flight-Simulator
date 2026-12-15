package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.FlightEvent.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link DronePhase}. */
public class DronePhaseTest {

  private static DroneSnapshot drone(String id, boolean active, boolean crashed, double battery) {
    return new DroneSnapshot(id, "Quadcopter", crashed ? "CRASHED" : active ? "FLYING" : "LANDED",
        active, crashed, new Vector3D(0, 0, active ? 10 : 0), Vector3D.ZERO, Vector3D.ZERO, 0.5,
        battery, 0.3, 1.5, Vector3D.ZERO, null);
  }

  private static FlightEvent event(double t, String id, Kind kind) {
    return new FlightEvent(t, id, kind, "");
  }

  @Test
  public void aDroneWithBatteryToSpareFliesNormally() {
    assertEquals(DronePhase.NORMAL, DronePhase.of(drone("d1", true, false, 0.5), List.of()));
    assertEquals(DronePhase.NORMAL, DronePhase.of(drone("d1", true, false, 0.2), List.of()),
        "exactly a fifth is not low yet");
  }

  @Test
  public void belowAFifthInTheAirItIsLow() {
    assertEquals(DronePhase.LOW_BATTERY,
        DronePhase.of(drone("d1", true, false, 0.19), List.of()));
    assertEquals(DronePhase.NORMAL, DronePhase.of(drone("d1", false, false, 0.1), List.of()),
        "on the ground it is in no danger");
  }

  @Test
  public void sentHomeItIsReturningUntilItLands() {
    DroneSnapshot d1 = drone("d1", true, false, 0.18);
    List<FlightEvent> sent = List.of(event(1, "d1", Kind.LANDED), event(2, "d1", Kind.LOW_BATTERY),
        event(2, "d1", Kind.RETURN_HOME), event(3, "q2", Kind.LANDED));
    assertEquals(DronePhase.RETURNING_HOME, DronePhase.of(d1, sent));
    List<FlightEvent> home = List.of(event(2, "d1", Kind.RETURN_HOME), event(9, "d1", Kind.LANDED));
    assertEquals(DronePhase.NORMAL, DronePhase.of(drone("d1", false, false, 0.1), home));
    assertEquals(DronePhase.NORMAL, DronePhase.of(drone("d2", true, false, 0.5), sent),
        "another drone's trip home is not its own");
  }

  @Test
  public void aWreckIsCrashedWhateverHappenedBefore() {
    assertEquals(DronePhase.CRASHED, DronePhase.of(drone("d1", false, true, 0.1),
        List.of(event(2, "d1", Kind.RETURN_HOME))));
  }

  @Test
  public void eachPhaseHasItsWordsAndColour() {
    DroneSnapshot d1 = drone("d1", true, false, 0.171);
    assertEquals("", DronePhase.NORMAL.tag(d1));
    assertEquals("", DronePhase.NORMAL.colour());
    assertEquals("LOW BATTERY 17 %", DronePhase.LOW_BATTERY.tag(d1));
    assertEquals("RETURNING HOME 17 %", DronePhase.RETURNING_HOME.tag(d1));
    assertEquals("CRASHED", DronePhase.CRASHED.tag(d1));
    assertEquals("RETURNING HOME 0 %", DronePhase.RETURNING_HOME.tag(drone("d1", true, false,
        -0.01)));
    assertEquals("#FBBF24", DronePhase.LOW_BATTERY.colour());
    assertEquals("#38BDF8", DronePhase.RETURNING_HOME.colour());
    assertEquals("#F87171", DronePhase.CRASHED.colour());
  }
}
