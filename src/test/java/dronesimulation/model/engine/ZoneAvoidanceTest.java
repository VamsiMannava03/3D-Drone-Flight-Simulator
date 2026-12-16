package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionValidator;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.world.NoFlyZone;
import dronesimulation.model.world.ZoneDetour;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Full flights past a no-fly zone through the real physics: a drone sent across the zone flies
 * round it and never enters, whether sent by a point or by a mission.
 */
public class ZoneAvoidanceTest {

  private static final NoFlyZone HOSPITAL = new NoFlyZone("hospital", 20, 46, 12, 30);
  private static final Vector3D WEST = new Vector3D(-10, 46, 15);
  private static final Vector3D EAST = new Vector3D(50, 46, 15);

  /** A drone west of the hospital: hovering at 15 m, or parked on the ground. */
  private static Function<SimulationClock, Scenario> westOfTheHospital(boolean flying) {
    return clock -> {
      Vector3D at = flying ? WEST : new Vector3D(WEST.x(), WEST.y(), 0);
      Drone drone = new DroneBuilder(DroneType.QUADCOPTER, "q1").position(at).build();
      Pilot pilot;
      if (flying) {
        drone.takeOff();
        drone.climbComplete();
        pilot = new Pilot(drone, new WaypointController(WEST));
      } else {
        pilot = new Pilot(drone, dronesimulation.model.control.NullFlightController.INSTANCE);
      }
      return new Scenario(List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere())),
          List.of(pilot), List.of(), List.of(HOSPITAL));
    };
  }

  /** Flies until the drone is near the goal and still, and returns the closest it came. */
  private static double fly(SimulationEngine engine, Vector3D goal, int maxSteps) {
    double closest = Double.MAX_VALUE;
    for (int i = 0; i < maxSteps; i++) {
      engine.step();
      DroneSnapshot d = engine.snapshot().drones().get(0);
      closest = Math.min(closest, Math.hypot(d.position().x() - HOSPITAL.centreX(),
          d.position().y() - HOSPITAL.centreY()));
      if (d.position().subtract(goal).magnitude() < 0.6 && d.velocity().magnitude() < 0.3) {
        break;
      }
    }
    return closest;
  }

  private static List<FlightEvent.Kind> kinds(SimulationEngine engine) {
    return engine.snapshot().events().stream().map(FlightEvent::kind).toList();
  }

  @Test
  public void aDroneSentAcrossTheZoneFliesRoundItAndArrives() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(true));
    assertTrue(engine.flyTo("q1", EAST));
    double closest = fly(engine, EAST, 6000);
    DroneSnapshot d = engine.snapshot().drones().get(0);
    assertTrue(d.position().subtract(EAST).magnitude() < 1, "arrived at " + d.position());
    assertTrue(closest > HOSPITAL.radius() + 2, "closest " + closest + " m from the centre");
    assertFalse(kinds(engine).contains(FlightEvent.Kind.ZONE_ENTERED), kinds(engine).toString());
    FlightEvent ordered = engine.snapshot().events().stream()
        .filter(e -> e.kind() == FlightEvent.Kind.ORDERED).findFirst().orElseThrow();
    assertTrue(ordered.detail().contains("round the hospital no-fly zone"), ordered.detail());
  }

  @Test
  public void goingRoundIsRepeatableAfterAJumpBack() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(true));
    engine.flyTo("q1", EAST);
    fly(engine, EAST, 1500);
    Vector3D first = engine.snapshot().drones().get(0).position();
    double time = engine.snapshot().time();
    engine.seek(0);
    engine.seek(time);
    assertEquals(first, engine.snapshot().drones().get(0).position());
  }

  @Test
  public void aDroneAboveTheCeilingFliesStraightOverButOneClimbingToItGoesRound() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(true));
    Vector3D high = new Vector3D(50, 46, 40);
    engine.flyTo("q1", high);
    List<FlightEvent> ordered = engine.snapshot().events().stream()
        .filter(e -> e.kind() == FlightEvent.Kind.ORDERED).toList();
    assertTrue(ordered.get(0).detail().contains("round"), "climbing from 15 m it would clip it");
    Vector3D above = new Vector3D(WEST.x(), WEST.y(), 40);
    engine.flyTo("q1", above); // straight up first
    fly(engine, above, 4000);
    engine.flyTo("q1", high);
    ordered = engine.snapshot().events().stream()
        .filter(e -> e.kind() == FlightEvent.Kind.ORDERED).toList();
    assertFalse(ordered.get(ordered.size() - 1).detail().contains("round"),
        ordered.get(ordered.size() - 1).detail());
  }

  @Test
  public void aPointInsideTheZoneIsRefused() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(true));
    IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
        () -> engine.flyTo("q1", new Vector3D(20, 46, 15)));
    assertEquals("A drone cannot be sent into the hospital no-fly zone", refused.getMessage());
  }

  @Test
  public void aMissionAcrossTheZoneFliesRoundItAndLands() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(false));
    engine.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(15), new GoToStep(EAST),
        new HoverStep(1), new LandStep())));
    double closest = Double.MAX_VALUE;
    boolean sawRoute = false;
    for (int i = 0; i < 9000 && !"LANDED".equals(engine.snapshot().drones().get(0).state());
        i++) {
      engine.step();
      DroneSnapshot d = engine.snapshot().drones().get(0);
      sawRoute |= d.missionStep().contains("round the hospital");
      closest = Math.min(closest, Math.hypot(d.position().x() - HOSPITAL.centreX(),
          d.position().y() - HOSPITAL.centreY()));
    }
    DroneSnapshot d = engine.snapshot().drones().get(0);
    assertEquals("LANDED", d.state());
    assertTrue(Math.hypot(d.position().x() - EAST.x(), d.position().y() - EAST.y()) < 1.5);
    assertTrue(sawRoute, "its card shows it going round");
    assertTrue(closest > HOSPITAL.radius() + 2, "closest " + closest);
    assertFalse(kinds(engine).contains(FlightEvent.Kind.ZONE_ENTERED));
  }

  @Test
  public void aDroneOnAMissionTakesTheWayRoundAsItsDetour() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(false));
    engine.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(15), new HoverStep(60),
        new LandStep())));
    for (int i = 0; i < 1500; i++) {
      engine.step();
    }
    assertTrue(engine.flyTo("q1", EAST));
    assertTrue(engine.snapshot().drones().get(0).missionStep().contains("round the hospital"));
    double closest = fly(engine, EAST, 6000);
    assertTrue(closest > HOSPITAL.radius() + 2, "closest " + closest);
    assertFalse(kinds(engine).contains(FlightEvent.Kind.ZONE_ENTERED));
  }

  @Test
  public void backOnItsMissionAfterADetourTheDroneGoesRoundTheZoneAgain() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(false));
    engine.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(15), new HoverStep(20),
        new GoToStep(WEST), new LandStep())));
    for (int i = 0; i < 1500; i++) {
      engine.step();
    }
    assertTrue(engine.flyTo("q1", EAST)); // the mission's way back west now crosses the zone
    double closest = Double.MAX_VALUE;
    boolean sawWayBack = false;
    for (int i = 0; i < 20000 && !"LANDED".equals(engine.snapshot().drones().get(0).state());
        i++) {
      engine.step();
      DroneSnapshot d = engine.snapshot().drones().get(0);
      sawWayBack |= d.missionStep().startsWith("goto -10.0") && d.missionStep().contains("round");
      closest = Math.min(closest, Math.hypot(d.position().x() - HOSPITAL.centreX(),
          d.position().y() - HOSPITAL.centreY()));
    }
    DroneSnapshot d = engine.snapshot().drones().get(0);
    assertEquals("LANDED", d.state());
    assertTrue(Math.hypot(d.position().x() - WEST.x(), d.position().y() - WEST.y()) < 1.5);
    assertTrue(sawWayBack, "the way back west goes round too");
    assertTrue(closest > HOSPITAL.radius() + 2, "closest " + closest);
    assertFalse(kinds(engine).contains(FlightEvent.Kind.ZONE_ENTERED));
  }

  @Test
  public void aMissionPointInsideTheZoneIsFlaggedAndNotFlown() {
    SimulationEngine engine = new SimulationEngine(westOfTheHospital(false));
    MissionPlan plan = new MissionPlan(List.of(new TakeOffStep(15),
        new GoToStep(new Vector3D(20, 46, 15)), new LandStep()));
    assertEquals(List.of(new MissionValidator.Problem(1,
        "the point is inside the hospital no-fly zone")), engine.checkMission("q1", plan));
    IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
        () -> engine.flyMission("q1", plan));
    assertEquals("Step 2 cannot be flown: the point is inside the hospital no-fly zone",
        refused.getMessage());
  }

  @Test
  public void describesTheWayRound() {
    assertEquals("goto 50.0 46.0 15.0 round the hospital", SimulationEngine.describe(
        new dronesimulation.model.missions.RouteStep(
            ZoneDetour.route(WEST, EAST, List.of(HOSPITAL)), "hospital")));
  }
}
