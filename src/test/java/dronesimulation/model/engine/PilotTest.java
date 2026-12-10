package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.AirData;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionRunner;
import dronesimulation.model.physics.DragArea;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link Pilot}. */
public class PilotTest {

  private static Quadcopter drone() {
    return new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05), Vector3D.ZERO);
  }

  @Test
  public void aPilotWithoutAMissionFliesWithItsOwnController() {
    FlightController hover = new HoverController(new Vector3D(0, 0, 5));
    Pilot pilot = new Pilot(drone(), hover);

    assertTrue(pilot.mission().isEmpty());
    assertSame(hover, pilot.flightController());
  }

  @Test
  public void aPilotOnAMissionFliesWithTheMissionsCurrentController() {
    Pilot pilot = Pilot.onMission(drone(), new MissionPlan(List.of(new GoToStep(Vector3D.UP))));
    MissionRunner runner = pilot.mission().orElseThrow();

    assertSame(NullFlightController.INSTANCE, pilot.controller());
    assertSame(runner.getController(), pilot.flightController());
  }

  @Test
  public void aPilotOnAMissionWithAirDataFliesItToo() {
    Pilot pilot = Pilot.onMission(drone(), new MissionPlan(List.of(new GoToStep(Vector3D.UP))),
        AirData.CALM);
    assertSame(pilot.mission().orElseThrow().getController(), pilot.flightController());
  }

  @Test
  public void rejectsMissingParts() {
    FlightController none = NullFlightController.INSTANCE;
    assertThrows(NullPointerException.class, () -> new Pilot(null, none));
    assertThrows(NullPointerException.class, () -> new Pilot(drone(), null));
    assertThrows(NullPointerException.class, () -> new Pilot(drone(), none, null));
    assertThrows(NullPointerException.class, () -> Pilot.onMission(drone(), null));
    assertThrows(NullPointerException.class, () -> Pilot.onMission(null,
        new MissionPlan(List.of(new GoToStep(Vector3D.UP)))));
    assertThrows(NullPointerException.class, () -> Pilot.onMission(drone(),
        new MissionPlan(List.of(new GoToStep(Vector3D.UP))), null));
  }
}
