package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionValidator.Problem;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.ConstantWind;
import dronesimulation.model.physics.Force;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.LiftForce;
import dronesimulation.model.physics.StandardAtmosphere;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link SimulationEngine#checkMission} and {@link SimulationEngine#flyMission}. */
public class MissionOrdersTest {

  private static final MissionPlan HOP =
      new MissionPlan(List.of(new TakeOffStep(5), new HoverStep(1), new LandStep()));

  /** One quadcopter parked at the origin with nothing to do, in calm air. */
  private static SimulationEngine parked() {
    return new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere())),
        List.of(new Pilot(new DroneBuilder(DroneType.QUADCOPTER, "q1").build(),
            NullFlightController.INSTANCE))));
  }

  private static void run(SimulationEngine engine, int steps) {
    for (int i = 0; i < steps; i++) {
      engine.step();
    }
  }

  private static List<FlightEvent.Kind> kinds(SimulationEngine engine) {
    return engine.getEvents().stream().map(FlightEvent::kind).toList();
  }

  @Test
  public void aParkedDroneFliesTheMissionItIsGiven() {
    SimulationEngine engine = parked();
    run(engine, 10);

    engine.flyMission("q1", HOP);
    run(engine, 3000);

    assertEquals("LANDED", engine.snapshot().drones().get(0).state());
    assertEquals(new FlightEvent(0.1, "q1", FlightEvent.Kind.ORDERED, "on a mission of 3 steps"),
        engine.getEvents().get(0));
    assertTrue(kinds(engine).contains(FlightEvent.Kind.MISSION_COMPLETE));
  }

  @Test
  public void checksAMissionAgainstTheDroneAsItIsNow() {
    SimulationEngine engine = parked();
    MissionPlan noTakeOff = new MissionPlan(List.of(new GoToStep(new Vector3D(5, 0, 5))));

    assertEquals(List.of(), engine.checkMission("q1", HOP));
    assertEquals(List.of(new Problem(0, "GoToStep: the drone must take off first")),
        engine.checkMission("q1", noTakeOff));

    engine.flyMission("q1", HOP);
    run(engine, 200); // in the air now, so it cannot take off again
    assertEquals(List.of(new Problem(0, "TakeOffStep: the drone is already in the air")),
        engine.checkMission("q1", HOP));
  }

  @Test
  public void refusesAMissionTheDroneCannotFly() {
    SimulationEngine engine = parked();
    MissionPlan noTakeOff = new MissionPlan(List.of(new GoToStep(new Vector3D(5, 0, 5))));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> engine.flyMission("q1", noTakeOff));
    assertEquals("Step 1 cannot be flown: GoToStep: the drone must take off first",
        e.getMessage());
    run(engine, 100);
    assertEquals("IDLE", engine.snapshot().drones().get(0).state());
    assertEquals(List.of(), engine.getEvents());
  }

  @Test
  public void aNewMissionReplacesTheOneBeingFlown() {
    SimulationEngine engine = parked();
    engine.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(5), new HoverStep(1000))));
    run(engine, 500);

    engine.flyMission("q1", new MissionPlan(List.of(new GoToStep(new Vector3D(3, 0, 5)),
        new LandStep())));
    run(engine, 3000);

    DroneSnapshot q1 = engine.snapshot().drones().get(0);
    assertEquals("LANDED", q1.state());
    assertEquals(3, q1.position().x(), 0.5);
  }

  @Test
  public void seekingBackReplaysTheMissionOrder() {
    SimulationEngine engine = parked();
    run(engine, 50);
    engine.flyMission("q1", HOP);
    run(engine, 400);
    Vector3D at = engine.snapshot().drones().get(0).position();
    List<FlightEvent> events = engine.getEvents();

    engine.seek(0.2);
    engine.seek(4.5);

    assertEquals(at, engine.snapshot().drones().get(0).position());
    assertEquals(events, engine.getEvents());
  }

  @Test
  public void resetForgetsTheMission() {
    SimulationEngine engine = parked();
    engine.flyMission("q1", HOP);
    engine.reset();
    run(engine, 300);
    assertEquals("IDLE", engine.snapshot().drones().get(0).state());
  }

  @Test
  public void aPlaneMissionGetsTheScenariosWind() {
    // A 5 m/s wind from behind the parked plane's nose: launched blind, it sinks back down;
    // knowing the wind, the mission turns it into the wind first and flies it
    ConstantWind wind = new ConstantWind(new Vector3D(5, 0, 0));
    StandardAtmosphere air = new StandardAtmosphere();
    List<Force> forces = List.of(new Gravity(), new AtmosphericDrag(air, wind),
        new LiftForce(air, wind));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(forces,
        List.of(new Pilot(new DroneBuilder(DroneType.FIXED_WING, "p1").build(),
            NullFlightController.INSTANCE))));

    engine.flyMission("p1", new MissionPlan(List.of(new TakeOffStep(20),
        new GoToStep(new Vector3D(-250, 0, 20)), new LandStep())));
    run(engine, 30000);

    assertTrue(kinds(engine).contains(FlightEvent.Kind.MISSION_COMPLETE), engine.getEvents()
        .toString());
    assertEquals("LANDED", engine.snapshot().drones().get(0).state());
  }

  @Test
  public void rejectsBadArguments() {
    SimulationEngine engine = parked();
    assertThrows(IllegalArgumentException.class, () -> engine.checkMission("nobody", HOP));
    assertThrows(IllegalArgumentException.class, () -> engine.flyMission("nobody", HOP));
    assertThrows(NullPointerException.class, () -> engine.checkMission(null, HOP));
    assertThrows(NullPointerException.class, () -> engine.checkMission("q1", null));
    assertThrows(NullPointerException.class, () -> engine.flyMission("q1", null));
  }

  @Test
  public void aPointSentDuringAMissionIsADetourAndTheMissionCarriesOn() {
    MissionPlan route = new MissionPlan(List.of(new TakeOffStep(10),
        new GoToStep(new Vector3D(20, 0, 10)), new HoverStep(1),
        new GoToStep(new Vector3D(0, 0, 10)), new LandStep()));
    Vector3D detour = new Vector3D(-15, 10, 8);
    SimulationEngine engine = parked();
    engine.flyMission("q1", route);
    run(engine, 500); // on its way out

    assertTrue(engine.flyTo("q1", detour));

    assertEquals(detour, engine.snapshot().drones().get(0).target());
    assertEquals("to (-15, 10, 8), then back to its mission",
        engine.getEvents().getLast().detail());
    double nearDetour = Double.MAX_VALUE;
    double nearWaypoint = Double.MAX_VALUE;
    boolean waypointAfterDetour = false;
    for (int i = 0; i < 8000; i++) {
      engine.step();
      Vector3D p = engine.snapshot().drones().get(0).position();
      nearDetour = Math.min(nearDetour, p.subtract(detour).magnitude());
      double toWaypoint = p.subtract(new Vector3D(20, 0, 10)).magnitude();
      if (nearDetour < 1 && toWaypoint < 1) {
        waypointAfterDetour = true;
      }
      nearWaypoint = Math.min(nearWaypoint, toWaypoint);
    }
    assertTrue(nearDetour < 1, "it went to the point: " + nearDetour);
    assertTrue(waypointAfterDetour, "then on to the waypoint it was flying to");
    DroneSnapshot q1 = engine.snapshot().drones().get(0);
    assertEquals("LANDED", q1.state(), "and finished its mission");
    assertTrue(q1.position().subtract(Vector3D.ZERO).magnitude() < 1, "home: " + q1.position());

    List<FlightEvent> events = engine.getEvents();
    engine.seek(0);
    engine.seek(85);
    assertEquals(events, engine.getEvents(), "a replay gives the detour at the same moment");
  }
}
