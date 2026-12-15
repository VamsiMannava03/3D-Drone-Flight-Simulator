package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.FlightEvent.Kind;
import dronesimulation.view.panel.EventAlerts.Alert;
import dronesimulation.view.panel.EventAlerts.Level;
import org.junit.jupiter.api.Test;

/** Tests for {@link EventAlerts}. */
public class EventAlertsTest {

  private static Alert of(Kind kind, String detail) {
    return EventAlerts.of(new FlightEvent(12, "d1", kind, detail));
  }

  @Test
  public void theMomentsThatChangeTheStoryGetABanner() {
    for (Kind kind : new Kind[] {Kind.PAYLOAD_DROPPED, Kind.PAYLOAD_REFUSED, Kind.LOW_BATTERY,
        Kind.RETURN_HOME, Kind.BATTERY_DEPLETED, Kind.CRASHED, Kind.ZONE_ENTERED}) {
      assertEquals(Level.ALERT, of(kind, "").level(), kind.name());
    }
  }

  @Test
  public void routineEventsGetANoteAndProgressNothing() {
    for (Kind kind : new Kind[] {Kind.TAKE_OFF, Kind.LANDED, Kind.MISSION_COMPLETE,
        Kind.ZONE_EXITED, Kind.PAYLOAD_PICKED_UP}) {
      assertEquals(Level.NOTICE, of(kind, "").level(), kind.name());
    }
    for (Kind kind : new Kind[] {Kind.COLLISION, Kind.MISSION_STEP_DONE, Kind.TARGET_REACHED,
        Kind.ORDERED}) {
      assertEquals(Level.QUIET, of(kind, "").level(), kind.name());
    }
  }

  @Test
  public void everyKindIsTold() {
    for (Kind kind : Kind.values()) {
      Alert alert = of(kind, "x");
      assertEquals(false, alert.headline().isBlank(), kind.name());
      assertEquals(false, alert.detail().isBlank(), kind.name());
    }
  }

  @Test
  public void theWordsSayWhoAndWhat() {
    assertEquals(new Alert(Level.ALERT, "PARCEL DROPPED", "d1 let go of its parcel: 0.5 kg"
        + " lighter", EventAlerts.PARCEL_COLOUR), of(Kind.PAYLOAD_DROPPED, "0.5 kg"));
    assertEquals("d1 let go of its parcel", of(Kind.PAYLOAD_DROPPED, "").detail());
    assertEquals(new Alert(Level.ALERT, "LOW BATTERY", "d1 is down to 20.0%", "#FBBF24"),
        of(Kind.LOW_BATTERY, "20.0%"));
    assertEquals("d1 is down to its reserve", of(Kind.LOW_BATTERY, "").detail());
    assertEquals(new Alert(Level.ALERT, "RETURNING HOME",
        "d1 abandons its mission and flies home to (2.0, -28.0)", "#38BDF8"),
        of(Kind.RETURN_HOME, "to (2.0, -28.0)"));
    assertEquals("d1 crashed: hit the ground at 5.1 m/s",
        of(Kind.CRASHED, "hit the ground at 5.1 m/s").detail());
    assertEquals("#F87171", of(Kind.CRASHED, "").colour());
    assertEquals("d1 entered hospital", of(Kind.ZONE_ENTERED, "hospital").detail());
    assertEquals("d1 has no power left", of(Kind.BATTERY_DEPLETED, "").detail());
    assertEquals("d1 refused it: too heavy", of(Kind.PAYLOAD_REFUSED, "too heavy").detail());
    assertEquals("d1 loaded its parcel: 0.5 kg", of(Kind.PAYLOAD_PICKED_UP, "0.5 kg").detail());
    assertEquals(new Alert(Level.NOTICE, "LANDED", "d1 landed", "#4ADE80"),
        of(Kind.LANDED, ""));
    assertEquals("d1 left a zone: hospital", of(Kind.ZONE_EXITED, "hospital").detail());
    assertEquals("12.00 s  d1 reached its target", of(Kind.TARGET_REACHED, "").detail());
  }

  @Test
  public void anAlertNeedsAllItsParts() {
    assertThrows(NullPointerException.class, () -> new Alert(null, "A", "b", "#fff"));
    assertThrows(NullPointerException.class, () -> new Alert(Level.ALERT, null, "b", "#fff"));
    assertThrows(NullPointerException.class, () -> new Alert(Level.ALERT, "A", null, "#fff"));
    assertThrows(NullPointerException.class, () -> new Alert(Level.ALERT, "A", "b", null));
  }
}
