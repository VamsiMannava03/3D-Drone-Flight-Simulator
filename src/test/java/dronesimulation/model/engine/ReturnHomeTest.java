package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.missions.DropPayloadStep;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionStep;
import dronesimulation.model.missions.NullMissionStep;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.StandardAtmosphere;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for the engine's return home on low battery (FR16), which a scenario switches on with
 * its return-home height, and for the mission step in each drone's snapshot.
 */
public class ReturnHomeTest {

  /**
   * A battery that runs low while the drone hovers near home, after a long trip out: the 20 %
   * left then lasts long enough to get home.
   */
  private static final double SMALL_BATTERY = 3.0;

  private static final MissionPlan FAR_AND_LONG = new MissionPlan(List.of(new TakeOffStep(10),
      new GoToStep(new Vector3D(60, 0, 10)), new GoToStep(new Vector3D(6, 0, 10)),
      new HoverStep(600), new LandStep()));

  private static SimulationEngine engine(double returnHomeHeight, MissionPlan plan) {
    return new SimulationEngine(clock -> {
      Drone q1 = new DroneBuilder(DroneType.QUADCOPTER, "q1")
          .battery(SMALL_BATTERY, DroneType.QUADCOPTER.fullThrottlePower()).build();
      return new Scenario(List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere())),
          List.of(Pilot.onMission(q1, plan)), List.of(), List.of(), returnHomeHeight);
    });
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
  public void aDroneIsSentHomeOnLowBatteryWhenTheScenarioAsks() {
    SimulationEngine engine = engine(10, FAR_AND_LONG);
    run(engine, 20_000);

    List<FlightEvent.Kind> kinds = kinds(engine);
    int low = kinds.indexOf(FlightEvent.Kind.LOW_BATTERY);
    assertTrue(low >= 0, kinds.toString());
    assertEquals(FlightEvent.Kind.RETURN_HOME, kinds.get(low + 1), kinds.toString());
    DroneSnapshot q1 = engine.snapshot().drones().get(0);
    assertEquals("LANDED", q1.state());
    assertTrue(Math.hypot(q1.position().x(), q1.position().y()) < 1.5, q1.position().toString());
  }

  @Test
  public void withoutAReturnHomeHeightTheDroneStaysOnItsMission() {
    SimulationEngine engine = engine(0, FAR_AND_LONG);
    run(engine, 20_000);

    assertTrue(kinds(engine).contains(FlightEvent.Kind.LOW_BATTERY));
    assertFalse(kinds(engine).contains(FlightEvent.Kind.RETURN_HOME));
    assertTrue(engine.snapshot().drones().get(0).crashed(), "it hovers on until it runs flat");
  }

  @Test
  public void aMissionTheUserGivesIsWatchedToo() {
    SimulationEngine engine = new SimulationEngine(clock -> {
      Drone q1 = new DroneBuilder(DroneType.QUADCOPTER, "q1")
          .battery(SMALL_BATTERY, DroneType.QUADCOPTER.fullThrottlePower()).build();
      return new Scenario(List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere())),
          List.of(new Pilot(q1, NullFlightController.INSTANCE)), List.of(), List.of(), 10);
    });
    run(engine, 10);
    engine.flyMission("q1", FAR_AND_LONG);
    run(engine, 20_000);

    assertTrue(kinds(engine).contains(FlightEvent.Kind.RETURN_HOME));
    assertEquals("LANDED", engine.snapshot().drones().get(0).state());
  }

  @Test
  public void aDroneThatStartedInTheAirIsNotWatched() {
    SimulationEngine engine = new SimulationEngine(clock -> {
      Drone q1 = new DroneBuilder(DroneType.QUADCOPTER, "q1").position(new Vector3D(0, 0, 10))
          .battery(SMALL_BATTERY, DroneType.QUADCOPTER.fullThrottlePower()).build();
      q1.takeOff();
      q1.climbComplete();
      return new Scenario(List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere())),
          List.of(Pilot.onMission(q1, new MissionPlan(List.of(new HoverStep(600))))),
          List.of(), List.of(), 10);
    });
    run(engine, 20_000);

    assertTrue(kinds(engine).contains(FlightEvent.Kind.LOW_BATTERY));
    assertFalse(kinds(engine).contains(FlightEvent.Kind.RETURN_HOME));
  }

  @Test
  public void theSameRunIsGivenAfterASeekBack() {
    SimulationEngine engine = engine(10, FAR_AND_LONG);
    run(engine, 20_000);
    List<FlightEvent> first = engine.getEvents();
    engine.seek(0);
    run(engine, 20_000);
    assertEquals(first, engine.getEvents());
  }

  @Test
  public void aScenarioRejectsANegativeOrEndlessReturnHomeHeight() {
    assertThrows(IllegalArgumentException.class,
        () -> new Scenario(List.of(), List.of(), List.of(), List.of(), -1));
    assertThrows(IllegalArgumentException.class,
        () -> new Scenario(List.of(), List.of(), List.of(), List.of(), Double.NaN));
    assertEquals(0, new Scenario(List.of(), List.of()).returnHomeHeight());
  }

  @Test
  public void theSnapshotSaysWhichMissionStepADroneIsFlying() {
    SimulationEngine engine = engine(0, FAR_AND_LONG);
    assertEquals("takeoff 10.0", engine.snapshot().drones().get(0).missionStep());
    run(engine, 1500);
    assertTrue(engine.snapshot().drones().get(0).missionStep().startsWith("goto")
        || engine.snapshot().drones().get(0).missionStep().startsWith("hover"),
        engine.snapshot().drones().get(0).missionStep());

    SimulationEngine none = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(new DroneBuilder(DroneType.QUADCOPTER, "q1").build(),
            new HoverController(new Vector3D(0, 0, 5))))));
    assertEquals("", none.snapshot().drones().get(0).missionStep());
  }

  @Test
  public void describesEveryKindOfStep() {
    assertEquals("takeoff 15.0", SimulationEngine.describe(new TakeOffStep(15)));
    assertEquals("goto 1.0 2.0 3.0",
        SimulationEngine.describe(new GoToStep(new Vector3D(1, 2, 3))));
    assertEquals("hover 5.0", SimulationEngine.describe(new HoverStep(5)));
    assertEquals("drop", SimulationEngine.describe(new DropPayloadStep()));
    assertEquals("land", SimulationEngine.describe(new LandStep()));
    assertEquals("", SimulationEngine.describe(NullMissionStep.INSTANCE));
    assertEquals("fly far away", SimulationEngine.describe(new FlyFarAwayStep()));
  }

  /** A step no mission file can hold, described from its class name. */
  private static final class FlyFarAwayStep implements MissionStep {
    @Override
    public boolean isValidFor(Drone drone) {
      return true;
    }

    @Override
    public void execute(Drone drone, double dt) {
    }

    @Override
    public boolean isComplete(Drone drone) {
      return true;
    }

    @Override
    public dronesimulation.model.control.FlightController controller() {
      return NullFlightController.INSTANCE;
    }

    @Override
    public MissionStep copy() {
      return new FlyFarAwayStep();
    }
  }

  @Test
  public void afterAResetADroneIsSentHomeOnce() {
    SimulationEngine engine = engine(10, FAR_AND_LONG);
    run(engine, 100);
    engine.reset();

    run(engine, 20_000);

    assertEquals(1, kinds(engine).stream().filter(k -> k == FlightEvent.Kind.RETURN_HOME).count());
  }
}
