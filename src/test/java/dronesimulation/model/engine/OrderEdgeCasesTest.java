package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.StandardAtmosphere;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Edge cases of the orders a user gives a drone with {@link SimulationEngine#flyTo}: a drone that
 * is landing, an order given while the step's events are delivered, and an order after the
 * drone's mission has ended while the scenario sends drones home on low battery.
 */
public class OrderEdgeCasesTest {

  private static final MissionPlan HOP =
      new MissionPlan(List.of(new TakeOffStep(5), new HoverStep(1), new LandStep()));
  private static final Vector3D POINT = new Vector3D(5, 0, 8);

  /** One quadcopter at the origin flying the given mission, in calm air. */
  private static SimulationEngine flying(MissionPlan plan, double batteryWh,
      double returnHomeHeight) {
    return new SimulationEngine(clock -> {
      Drone q1 = new DroneBuilder(DroneType.QUADCOPTER, "q1")
          .battery(batteryWh, DroneType.QUADCOPTER.fullThrottlePower()).build();
      return new Scenario(List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere())),
          List.of(Pilot.onMission(q1, plan)), List.of(), List.of(), returnHomeHeight);
    });
  }

  private static DroneSnapshot q1(SimulationEngine engine) {
    return engine.snapshot().drones().get(0);
  }

  /** Steps until the drone is in the state, at most the given number of steps. */
  private static void runUntilState(SimulationEngine engine, String state, int most) {
    for (int i = 0; i < most && !q1(engine).state().equals(state); i++) {
      engine.step();
    }
  }

  private static long ordered(SimulationEngine engine) {
    return engine.getEvents().stream().filter(e -> e.kind() == FlightEvent.Kind.ORDERED).count();
  }

  @Test
  public void aQuadcopterThatIsLandingTakesNoOrder() {
    SimulationEngine engine = flying(HOP, 50, 0);
    runUntilState(engine, "LANDING", 3000);

    assertFalse(engine.flyTo("q1", POINT));
  }

  @Test
  public void aQuadcopterThatIsLandingKeepsLanding() {
    SimulationEngine engine = flying(HOP, 50, 0);
    runUntilState(engine, "LANDING", 3000);
    engine.flyTo("q1", POINT);

    runUntilState(engine, "LANDED", 3000);

    assertEquals("LANDED", q1(engine).state());
  }

  @Test
  public void anOrderGivenWhileEventsAreDeliveredIsGivenOnce() {
    SimulationEngine engine = flying(HOP, 50, 0);
    engine.subscribe(event -> {
      if (event.type() == SimulationEventType.MISSION_STEP_DONE && ordered(engine) == 0) {
        engine.flyTo("q1", POINT);
      }
    });

    for (int i = 0; i < 1000; i++) {
      engine.step();
    }

    assertEquals(1, ordered(engine));
  }

  @Test
  public void aDroneSentAfterItsMissionEndedIsNotSentHomeByTheOldMission() {
    // a 3 Wh battery runs low after about a minute of hovering
    SimulationEngine engine = flying(
        new MissionPlan(List.of(new TakeOffStep(5), new HoverStep(1))), 3, 10);
    for (int i = 0; i < 3000 && !q1(engine).missionStep().isEmpty(); i++) {
      engine.step();
    }
    assertTrue(engine.flyTo("q1", POINT), "flying when its mission ended");

    for (int i = 0; i < 15_000; i++) {
      engine.step();
    }

    assertFalse(engine.getEvents().stream().anyMatch(e -> e.kind() == FlightEvent.Kind.RETURN_HOME),
        "only a drone still on its mission is sent home: " + engine.getEvents());
  }

  @Test
  public void aDroneSentAfterItsMissionEndedFliesToThePoint() {
    SimulationEngine engine = flying(
        new MissionPlan(List.of(new TakeOffStep(5), new HoverStep(1))), 50, 0);
    for (int i = 0; i < 3000 && !q1(engine).missionStep().isEmpty(); i++) {
      engine.step();
    }
    engine.flyTo("q1", POINT);
    assertEquals(POINT, q1(engine).target());
  }

  @Test
  public void aDetourBeforeALandingStillTakesOffAgainAfterIt() {
    SimulationEngine engine = flying(new MissionPlan(List.of(new TakeOffStep(5),
        new GoToStep(new Vector3D(-5, 0, 5)), new LandStep(), new TakeOffStep(5),
        new HoverStep(1), new LandStep())), 50, 0);
    runUntilState(engine, "FLYING", 3000);
    assertTrue(engine.flyTo("q1", POINT), "the detour is taken on the way to the waypoint");

    for (int i = 0; i < 8000; i++) {
      engine.step();
    }

    assertEquals(2, engine.getEvents().stream()
        .filter(e -> e.kind() == FlightEvent.Kind.TAKE_OFF).count());
  }

  @Test
  public void seekingTooFarSaysHowFarItCanGo() {
    SimulationEngine engine = flying(HOP, 50, 0);
    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> engine.seek(1000));
    assertTrue(e.getMessage().startsWith("Can only seek up to 60.00 s"), e.getMessage());
  }
}
