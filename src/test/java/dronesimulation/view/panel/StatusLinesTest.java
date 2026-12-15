package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.AbstractDrone;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.world.NoFlyZone;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link StatusLines}. */
public class StatusLinesTest {

  @Test
  public void showsTheSelectedDronesStatus() {
    DroneSnapshot drone = new DroneSnapshot("q1", "Quadcopter", "FLYING", true, false,
        new Vector3D(0, 0, 12),
        new Vector3D(3, 4, 0), Vector3D.UP, 0.493, 0.8, 0.3, 1.5, Vector3D.ZERO,
        new Vector3D(0, 0, 15));

    assertEquals(List.of(
        List.of("Drone", "q1 (Quadcopter)"),
        List.of("State", "FLYING"),
        List.of("Mass", "1.50 kg"),
        List.of("Altitude", "12.0 m"),
        List.of("Speed", "5.0 m/s"),
        List.of("Wind", "calm air"),
        List.of("Throttle", "49 %"),
        List.of("Battery", "80.0 % (draining at 49 % throttle)"),
        List.of("Target", "3.0 m away"),
        List.of("Mission step", "no mission")), StatusLines.of(drone));
  }

  @Test
  public void showsWhenThereIsNoDroneOrTarget() {
    assertEquals(List.of(List.of("Drone", "none selected")), StatusLines.of(null));
    DroneSnapshot drone = new DroneSnapshot("q1", "Quadcopter", "LANDED", false, false,
        Vector3D.ZERO,
        Vector3D.ZERO, Vector3D.ZERO, 0, 1, 0.3, 1.5, Vector3D.ZERO, null);
    assertEquals(List.of("Target", "none"), StatusLines.of(drone).get(8));
  }

  @Test
  public void crashesStandOutFromLandings() {
    assertEquals("#F87171", StatusLines.colourOf(FlightEvent.Kind.CRASHED));
    assertNotEquals(StatusLines.colourOf(FlightEvent.Kind.CRASHED),
        StatusLines.colourOf(FlightEvent.Kind.LANDED));
    for (FlightEvent.Kind kind : FlightEvent.Kind.values()) {
      assertEquals(7, StatusLines.colourOf(kind).length(), kind.name());
    }
  }

  @Test
  public void eachStateHasABadgeColour() {
    assertEquals("#F87171", StatusLines.stateColour("CRASHED"));
    assertEquals("#4ADE80", StatusLines.stateColour("LANDED"));
    assertEquals("#38BDF8", StatusLines.stateColour("FLYING"));
    assertEquals("#FBBF24", StatusLines.stateColour("LANDING"));
    assertEquals("#94A3B8", StatusLines.stateColour("IDLE"));
  }

  @Test
  public void theSummaryGivesHeightSpeedAndDistanceToGo() {
    DroneSnapshot drone = new DroneSnapshot("q1", "Quadcopter", "FLYING", true, false,
        new Vector3D(0, 0, 12),
        new Vector3D(3, 4, 0), Vector3D.UP, 0.5, 1, 0.3, 1.5, Vector3D.ZERO,
        new Vector3D(0, 0, 15));
    assertEquals("12.0 m up  \u00B7  5.0 m/s  \u00B7  3.0 m to go", StatusLines.summary(drone));
    DroneSnapshot wreck = new DroneSnapshot("q3", "Quadcopter", "CRASHED", false, true,
        Vector3D.ZERO,
        Vector3D.ZERO, Vector3D.ZERO, 0, 1, 0.3, 1.5, Vector3D.ZERO, null);
    assertEquals("0.0 m up  \u00B7  0.0 m/s", StatusLines.summary(wreck));
  }

  @Test
  public void theBatteryTurnsAmberThenRedAsItRunsDown() {
    assertEquals("#4ADE80", StatusLines.batteryColour(1));
    assertEquals("#4ADE80", StatusLines.batteryColour(StatusLines.GOOD_BATTERY_LEVEL));
    assertEquals("#FBBF24", StatusLines.batteryColour(0.49));
    assertEquals("#FBBF24", StatusLines.batteryColour(AbstractDrone.LOW_BATTERY_LEVEL));
    assertEquals("#F87171", StatusLines.batteryColour(0.19));
    assertEquals("#F87171", StatusLines.batteryColour(0));
  }

  @Test
  public void theBatteryIsShownToOneDecimalSoItIsSeenGoingDown() {
    assertEquals("100.0 %", StatusLines.batteryPercent(1));
    assertEquals("99.9 %", StatusLines.batteryPercent(0.9991));
    assertEquals("42.1 %", StatusLines.batteryPercent(0.421));
    assertEquals("0.0 %", StatusLines.batteryPercent(-0.1));
  }

  @Test
  public void saysWhetherTheBatteryIsDraining() {
    assertEquals(" (draining at 50 % throttle)", StatusLines.batteryUse(drone(1, true, false)));
    assertEquals(" (not draining: on the ground)",
        StatusLines.batteryUse(drone(1, false, false)));
    assertEquals(" (not draining: crashed)", StatusLines.batteryUse(drone(0.4, false, true)));
    assertEquals(" (empty)", StatusLines.batteryUse(drone(0, true, false)));
  }

  private static DroneSnapshot drone(double battery, boolean active, boolean crashed) {
    return new DroneSnapshot("q1", "Quadcopter", "FLYING", active, crashed, Vector3D.ZERO,
        Vector3D.ZERO, Vector3D.UP, 0.5, battery, 0.3, 1.5, Vector3D.ZERO, null);
  }

  @Test
  public void aDroneInsideANoFlyZoneIsFlagged() {
    List<NoFlyZone> zones = List.of(new NoFlyZone("hospital", 0, 0, 10, 30),
        new NoFlyZone("school", 50, 0, 10, 30));
    DroneSnapshot inside = drone(new Vector3D(3, 4, 20), false);
    DroneSnapshot above = drone(new Vector3D(3, 4, 31), false);
    DroneSnapshot crashed = drone(new Vector3D(3, 4, 0), true);

    assertEquals(List.of("hospital"), StatusLines.zonesOf(inside, zones));
    assertEquals(List.of(), StatusLines.zonesOf(above, zones));
    assertEquals(List.of(), StatusLines.zonesOf(crashed, zones));
  }

  private static DroneSnapshot drone(Vector3D position, boolean crashed) {
    return new DroneSnapshot("q1", "Quadcopter", crashed ? "CRASHED" : "FLYING", !crashed,
        crashed, position, Vector3D.ZERO, Vector3D.ZERO, 0.5, 1, 0.3, 1.5, Vector3D.ZERO, null);
  }

  @Test
  public void showsTheMassAndTheMissionStep() {
    DroneSnapshot onMission = new DroneSnapshot("q1", "Quadcopter", "FLYING", true, false,
        Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO, 0.5, 1, 0.3, 2, Vector3D.ZERO, null,
        "goto 10.0 5.0 15.0");
    assertEquals("2.00 kg  ·  step: goto 10.0 5.0 15.0",
        StatusLines.massAndStep(onMission));
    assertEquals("goto 10.0 5.0 15.0", StatusLines.missionStep(onMission));
    DroneSnapshot free = new DroneSnapshot("q1", "Quadcopter", "FLYING", true, false,
        Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO, 0.5, 1, 0.3, 1.5, Vector3D.ZERO, null);
    assertEquals("1.50 kg  ·  no mission", StatusLines.massAndStep(free));
    assertEquals("no mission", StatusLines.missionStep(free));
  }

  private static DroneSnapshot specced(double mass, double maxThrust, double capacity) {
    return new DroneSnapshot("q1", "Quadcopter", "FLYING", true, false, Vector3D.ZERO,
        Vector3D.ZERO, Vector3D.UP, 0.5, 1, 0.3, mass, Vector3D.ZERO, null, "", maxThrust,
        capacity);
  }

  @Test
  public void theSpecsLineShowsThrustBatteryAndTheThrottleToHover() {
    // 2 kg * 9.81 / 40 N = 49 %
    assertEquals("max 40.0 N  \u00B7  50.0 Wh  \u00B7  hovers at 49 %",
        StatusLines.specs(specced(2, 40, 50)));
  }

  @Test
  public void droppingAPayloadLowersTheThrottleToHover() {
    assertEquals("49 %", StatusLines.hoverThrottle(specced(2, 40, 50)));
    assertEquals("37 %", StatusLines.hoverThrottle(specced(1.5, 40, 50)));
  }

  @Test
  public void aDroneHeavierThanItsThrustCannotHover() {
    assertEquals("100 %", StatusLines.hoverThrottle(specced(40 / 9.81, 40, 50)));
    assertEquals("too heavy to hover", StatusLines.hoverThrottle(specced(4.1, 40, 50)));
  }

  @Test
  public void withoutSpecsThereIsNoSpecsLine() {
    DroneSnapshot unknown = drone(1, true, false);
    assertEquals("", StatusLines.specs(unknown));
    assertEquals("unknown", StatusLines.hoverThrottle(unknown));
    assertEquals(10, StatusLines.of(unknown).size());
  }

  @Test
  public void theDetailsListTheSpecsAfterTheMass() {
    List<List<String>> rows = StatusLines.of(specced(2, 40, 50));
    assertEquals(13, rows.size());
    assertEquals(List.of("Mass", "2.00 kg"), rows.get(2));
    assertEquals(List.of("Max thrust", "40.0 N"), rows.get(3));
    assertEquals(List.of("Battery capacity", "50.0 Wh"), rows.get(4));
    assertEquals(List.of("Hover throttle", "49 %"), rows.get(5));
    assertEquals("Altitude", rows.get(6).get(0));
  }

  @Test
  public void aDroneCarryingAParcelShowsItsWeight() {
    DroneSnapshot carrying = new DroneSnapshot("d1", "Quadcopter", "FLYING", true, false,
        new Vector3D(0, 0, 12), Vector3D.ZERO, Vector3D.UP, 0.66, 0.8, 0.3, 2.0, Vector3D.ZERO,
        null, "", 30, 5, 0.5);
    assertEquals(List.of("Parcel", "0.50 kg"), StatusLines.of(carrying).get(3));
    DroneSnapshot empty = new DroneSnapshot("d1", "Quadcopter", "FLYING", true, false,
        new Vector3D(0, 0, 12), Vector3D.ZERO, Vector3D.UP, 0.5, 0.8, 0.3, 1.5, Vector3D.ZERO,
        null, "", 30, 5);
    assertEquals("Max thrust", StatusLines.of(empty).get(3).get(0));
  }

  @Test
  public void aRefusedParcelIsShownInRedAndAPickUpQuietly() {
    assertEquals("#F87171", StatusLines.colourOf(FlightEvent.Kind.PAYLOAD_REFUSED));
    assertEquals("#94A3B8", StatusLines.colourOf(FlightEvent.Kind.PAYLOAD_PICKED_UP));
  }
}
