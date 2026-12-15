package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.HoverController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.control.WaypointController;
import dronesimulation.model.drones.Battery;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.GustyWind;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StandardAtmosphere;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** Tests for {@link SimulationEngine}. */
public class SimulationEngineTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final DragArea DRAG = new DragArea(0.02, 0.05);

  private static Quadcopter flying(String id, Vector3D position) {
    Quadcopter drone = new Quadcopter(id, 1.5, 30, 0.3, DRAG, position);
    drone.takeOff();
    drone.climbComplete();
    return drone;
  }

  /** One flying drone with no controller, under gravity only. */
  private static Function<SimulationClock, Scenario> drop(double height) {
    return clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(flying("q1", new Vector3D(0, 0, height)),
            NullFlightController.INSTANCE)));
  }

  /** Two drones hovering in seeded gusty wind, for the determinism tests. */
  private static Scenario gusty(SimulationClock clock) {
    GustyWind wind = new GustyWind(new Vector3D(2, 1, 0), 1.5, 0.5, 2, 42, clock);
    return new Scenario(List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere(), wind)),
        List.of(
            new Pilot(flying("a", new Vector3D(0, 0, 10)), new HoverController(new Vector3D(5, 0, 12))),
            new Pilot(flying("b", new Vector3D(3, 3, 5)), new HoverController(new Vector3D(0, 4, 8)))));
  }

  @Test
  public void startsAtTimeZeroWithTheScenarioDrones() {
    SimulationEngine engine = new SimulationEngine(drop(10));

    WorldSnapshot snapshot = engine.snapshot();
    assertEquals(0, snapshot.time());
    assertEquals(0, snapshot.steps());
    assertFalse(snapshot.paused());
    assertEquals(1, snapshot.timeScale());
    assertEquals(1, snapshot.drones().size());
    assertEquals("q1", snapshot.drones().get(0).id());
    assertEquals(new Vector3D(0, 0, 10), snapshot.drones().get(0).position());
  }

  @Test
  public void aStepMovesTheClockAndTheBodies() {
    SimulationEngine engine = new SimulationEngine(drop(10));

    engine.step();

    assertEquals(DT, engine.getTime(), 1e-12);
    double g = PhysicsConstants.GRAVITY;
    Drone drone = engine.getDrones().get(0);
    assertEquals(-g * DT, drone.getVelocity().z(), 1e-12);
    assertEquals(10 - g * DT * DT, drone.getPosition().z(), 1e-12);
  }

  @Test
  public void theGroundStopsAFallingDroneAndItLandsGently() {
    SimulationEngine engine = new SimulationEngine(drop(0.4));

    for (int i = 0; i < 100; i++) {
      engine.step();
    }

    DroneSnapshot drone = engine.snapshot().drones().get(0);
    assertEquals(0, drone.position().z());
    assertEquals("LANDED", drone.state());
  }

  @Test
  public void aHardFallCrashesTheDrone() {
    SimulationEngine engine = new SimulationEngine(drop(5));

    for (int i = 0; i < 200; i++) {
      engine.step();
    }

    assertEquals("CRASHED", engine.snapshot().drones().get(0).state());
  }

  @Test
  public void anIdleDroneIsNotMovedOrControlled() {
    FlightController failing = (drone, dt) -> {
      throw new AssertionError("an idle drone must not be asked for a command");
    };
    Quadcopter idle = new Quadcopter("idle", 1.5, 30, 0.3, DRAG, new Vector3D(1, 2, 3));
    SimulationEngine engine = new SimulationEngine(
        clock -> new Scenario(List.of(new Gravity()), List.of(new Pilot(idle, failing))));

    engine.step();

    assertEquals(new Vector3D(1, 2, 3), idle.getPosition());
    assertEquals("IDLE", engine.snapshot().drones().get(0).state());
  }

  @Test
  public void theControllerSetsTheThrottle() {
    Quadcopter drone = flying("q1", new Vector3D(0, 0, 10));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(drone, new HoverController(new Vector3D(0, 0, 10))))));

    engine.step();

    assertTrue(drone.getThrottle() > 0, "the hover controller holds the drone up");
    assertEquals(drone.getThrottle(), engine.snapshot().drones().get(0).throttle());
  }

  @Test
  public void advanceTurnsRealTimeIntoWholeSteps() {
    SimulationEngine engine = new SimulationEngine(drop(100));

    assertEquals(10, engine.advance(0.1));
    assertEquals(0, engine.advance(0.004));
    assertEquals(1, engine.advance(0.006), "the rest of the last call is kept");
    assertEquals(0, engine.advance(0));
    assertEquals(11, engine.snapshot().steps());
  }

  @Test
  public void manySmallFramesGiveTheSameStepsAsOneLargeOne() {
    SimulationEngine frames = new SimulationEngine(drop(100));
    SimulationEngine once = new SimulationEngine(drop(100));

    int total = 0;
    for (int i = 0; i < 60; i++) {
      total += frames.advance(1.0 / 60);
    }
    once.advance(1);

    assertEquals(100, total);
    assertEquals(once.snapshot(), frames.snapshot());
  }

  @Test
  public void theSpeedScalesTheSteps() {
    SimulationEngine engine = new SimulationEngine(drop(100));

    engine.setTimeScale(2);
    assertEquals(20, engine.advance(0.1));
    engine.setTimeScale(0.5);
    assertEquals(5, engine.advance(0.1));
    assertEquals(0.5, engine.getTimeScale());
    assertEquals(0.5, engine.snapshot().timeScale());
  }

  @Test
  public void aLongFrameRunsAtMostTheCapAndDropsTheBacklog() {
    SimulationEngine engine = new SimulationEngine(drop(10_000));

    assertEquals(SimulationEngine.MAX_STEPS_PER_ADVANCE, engine.advance(60));
    assertEquals(1, engine.advance(DT), "the backlog was dropped");
  }

  @Test
  public void pausingStopsAdvanceButNotStep() {
    SimulationEngine engine = new SimulationEngine(drop(100));

    engine.pause();
    assertTrue(engine.isPaused());
    assertTrue(engine.snapshot().paused());
    assertEquals(0, engine.advance(1));
    engine.step();
    assertEquals(1, engine.snapshot().steps(), "a single step still runs while paused");

    engine.resume();
    assertFalse(engine.isPaused());
    assertEquals(10, engine.advance(0.1));
  }

  @Test
  public void resetStartsTheScenarioAgainAndKeepsPauseAndSpeed() {
    SimulationEngine engine = new SimulationEngine(drop(10));
    Drone first = engine.getDrones().get(0);
    engine.advance(1);
    engine.setTimeScale(3);
    engine.pause();

    engine.reset();

    assertEquals(0, engine.getTime());
    assertNotSame(first, engine.getDrones().get(0), "the scenario builds new drones");
    assertEquals(new Vector3D(0, 0, 10), engine.getDrones().get(0).getPosition());
    assertTrue(engine.isPaused());
    assertEquals(3, engine.getTimeScale());
  }

  @Test
  public void resetDropsTimeOwedFromBeforeIt() {
    SimulationEngine engine = new SimulationEngine(drop(100));
    engine.advance(0.005);

    engine.reset();

    assertEquals(0, engine.advance(0.005));
  }

  @Test
  public void theSameScenarioAlwaysGivesTheSameResult() {
    SimulationEngine first = new SimulationEngine(SimulationEngineTest::gusty);
    SimulationEngine second = new SimulationEngine(SimulationEngineTest::gusty);

    for (int i = 0; i < 500; i++) {
      first.step();
    }
    second.setTimeScale(5);
    for (int i = 0; i < 50; i++) {
      second.advance(0.02); // 10 steps a frame at five times the speed
    }

    assertEquals(first.snapshot().drones(), second.snapshot().drones());
  }

  @Test
  public void aResetRunRepeatsTheFirstRunExactly() {
    SimulationEngine engine = new SimulationEngine(SimulationEngineTest::gusty);
    for (int i = 0; i < 300; i++) {
      engine.step();
    }
    WorldSnapshot firstRun = engine.snapshot();

    engine.reset();
    for (int i = 0; i < 300; i++) {
      engine.step();
    }

    assertEquals(firstRun, engine.snapshot());
  }

  @Test
  public void snapshotsGiveEachDroneItsHomeTargetAndThrust() {
    Vector3D hoverAt = new Vector3D(0, 0, 10);
    Vector3D flyTo = new Vector3D(5, 5, 5);
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(flying("h", new Vector3D(0, 0, 9)), new HoverController(hoverAt)),
            new Pilot(flying("w", new Vector3D(1, 0, 9)), new WaypointController(flyTo)),
            new Pilot(flying("n", new Vector3D(2, 0, 9)), NullFlightController.INSTANCE))));

    engine.step();
    List<DroneSnapshot> drones = engine.snapshot().drones();

    assertEquals(hoverAt, drones.get(0).target());
    assertEquals(flyTo, drones.get(1).target());
    assertNull(drones.get(2).target());
    assertEquals(new Vector3D(0, 0, 9), drones.get(0).home(), "home is the start, not now");
    assertEquals("Quadcopter", drones.get(0).type());
    assertTrue(drones.get(0).thrust().z() > 0);
    assertEquals(Vector3D.ZERO, drones.get(2).thrust());
  }

  @Test
  public void theDronesListCannotBeChanged() {
    SimulationEngine engine = new SimulationEngine(drop(10));

    assertThrows(UnsupportedOperationException.class, () -> engine.getDrones().clear());
    assertThrows(UnsupportedOperationException.class,
        () -> engine.snapshot().drones().clear());
  }

  @Test
  public void rejectsInvalidInput() {
    assertThrows(NullPointerException.class, () -> new SimulationEngine(null));
    assertThrows(NullPointerException.class, () -> new SimulationEngine(clock -> null));
    SimulationEngine engine = new SimulationEngine(drop(10));
    assertThrows(IllegalArgumentException.class, () -> engine.advance(-0.1));
    assertThrows(IllegalArgumentException.class, () -> engine.advance(Double.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> engine.advance(Double.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> engine.setTimeScale(0.05));
    assertThrows(IllegalArgumentException.class, () -> engine.setTimeScale(11));
    assertThrows(IllegalArgumentException.class, () -> engine.setTimeScale(Double.NaN));
  }

  @Test
  public void aThrowingControllerChangesNoDroneAndTheStepIsNotCounted() {
    Quadcopter first = flying("first", new Vector3D(0, 0, 10));
    int[] calls = {0};
    FlightController failsFifthTime = (drone, dt) -> {
      if (++calls[0] == 5) {
        throw new IllegalStateException("controller failure");
      }
      return NullFlightController.INSTANCE.decide(drone, dt);
    };
    HoverController hover = new HoverController(new Vector3D(0, 0, 10));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(first, hover),
            new Pilot(flying("second", new Vector3D(5, 0, 10)), failsFifthTime))));

    Quadcopter alone = flying("first", new Vector3D(0, 0, 10));
    SimulationEngine reference = new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity()), List.of(new Pilot(alone, new HoverController(
            new Vector3D(0, 0, 10))))));
    for (int i = 0; i < 4; i++) {
      reference.step();
    }

    assertThrows(IllegalStateException.class, () -> engine.advance(0.1));

    assertEquals(4, engine.snapshot().steps(), "four steps ran before the failure");
    assertEquals(alone.getThrottle(), first.getThrottle(), "not commanded for the 5th step");
    assertEquals(alone.getPosition(), first.getPosition());
    assertEquals(6, engine.advance(0), "the 6 steps still owed run, not 10");
    assertEquals(10, engine.snapshot().steps(), "0.1 s gave exactly 10 steps in all");
  }

  @Test
  public void aControllerThatReturnsNoCommandIsNamed() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(flying("q7", new Vector3D(0, 0, 10)), (drone, dt) -> null))));

    NullPointerException e = assertThrows(NullPointerException.class, engine::step);
    assertTrue(e.getMessage().contains("q7"), e.getMessage());
    assertEquals(0, engine.snapshot().steps());
  }

  @Test
  public void resetRefusesAFactoryThatGivesBackTheSameDrones() {
    Quadcopter reused = flying("q1", new Vector3D(0, 0, 10));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(reused, NullFlightController.INSTANCE))));

    IllegalStateException e = assertThrows(IllegalStateException.class, engine::reset);
    assertTrue(e.getMessage().contains("q1"), e.getMessage());
  }

  @Test
  public void theEngineDoesNotDriveTheLifecycle() {
    // apart, since a drone that takes off into a parked one crashes both
    Quadcopter idle = new Quadcopter("idle", 1.5, 30, 0.3, DRAG, new Vector3D(10, 0, 0));
    Quadcopter climbing = new Quadcopter("climbing", 1.5, 30, 0.3, DRAG, Vector3D.ZERO);
    climbing.takeOff();
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(idle, NullFlightController.INSTANCE),
            new Pilot(climbing, new HoverController(new Vector3D(0, 0, 5))))));

    for (int i = 0; i < 1000; i++) {
      engine.step();
    }

    assertEquals("IDLE", idle.getState().name(), "only a mission takes off");
    assertEquals("TAKING_OFF", climbing.getState().name(), "only a mission ends the climb");
    assertTrue(climbing.getPosition().z() > 4, "but the controller still flies it");
  }

  @Test
  public void theFirstStepIsExactlyControlsThenPhysics() {
    Vector3D above = new Vector3D(0, 0, 12);
    Quadcopter drone = flying("q1", new Vector3D(0, 0, 10));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(drone, new HoverController(above)))));
    ControlCommand expected = new HoverController(above)
        .decide(flying("copy", new Vector3D(0, 0, 10)), DT);

    engine.step();

    double g = PhysicsConstants.GRAVITY;
    double vz = (expected.throttle() * 30 * expected.direction().z() - 1.5 * g) / 1.5 * DT;
    assertEquals(expected.throttle(), drone.getThrottle(), 1e-12);
    assertEquals(expected.direction(), drone.getThrustDirection());
    assertEquals(vz, drone.getVelocity().z(), 1e-12, "the new throttle already pushed");
    assertTrue(vz > 0, "climbing towards a target above");
    assertEquals(10 + vz * DT, drone.getPosition().z(), 1e-12);
  }

  @Test
  public void aSidewaysTargetTiltsTheThrustAndMovesTheDrone() {
    Quadcopter drone = flying("q1", new Vector3D(0, 0, 10));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(drone, new HoverController(new Vector3D(10, 0, 10))))));

    for (int i = 0; i < 200; i++) {
      engine.step();
    }

    assertTrue(drone.getPosition().x() > 1, "and the drone moved along x: "
        + drone.getPosition().x());
  }

  @Test
  public void theEngineResetsTheControllersWhenItBuilds() {
    int[] resets = {0};
    FlightController counting = new FlightController() {
      @Override
      public ControlCommand decide(Drone drone, double dt) {
        return NullFlightController.INSTANCE.decide(drone, dt);
      }

      @Override
      public void reset() {
        resets[0]++;
      }
    };
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(flying("q1", new Vector3D(0, 0, 10)), counting))));
    assertEquals(1, resets[0], "reset when first built");

    engine.reset();

    assertEquals(2, resets[0], "and again on reset");
  }

  @Test
  public void theFactoryGetsTheEnginesOwnClock() {
    SimulationClock[] given = new SimulationClock[1];
    SimulationEngine engine = new SimulationEngine(clock -> {
      given[0] = clock;
      return new Scenario(List.of(new Gravity()), List.of(new Pilot(
          flying("q1", new Vector3D(0, 0, 100)), NullFlightController.INSTANCE)));
    });

    for (int i = 0; i < 37; i++) {
      engine.step();
    }

    assertEquals(engine.getTime(), given[0].now(), 1e-12, "gusts read the time that passes");
    assertEquals(0.37, given[0].now(), 1e-9);
  }

  @Test
  public void aDroneWithAnEmptyBatteryShowsNoThrust() {
    SimulationEngine engine = new SimulationEngine(clock -> {
      // a tiny battery that the first step at any throttle empties
      Quadcopter drone = new Quadcopter("flat", 1.5, 30, 0.3, DRAG, new Battery(1e-9, 1000),
          new Vector3D(0, 0, 50));
      drone.takeOff();
      drone.climbComplete();
      return new Scenario(List.of(new Gravity()),
          List.of(new Pilot(drone, new HoverController(new Vector3D(0, 0, 50)))));
    });
    engine.step();
    engine.step();
    DroneSnapshot snapshot = engine.snapshot().drones().get(0);
    assertEquals(0, snapshot.batteryLevel(), 0);
    assertTrue(snapshot.throttle() > 0, "the controller still asks for thrust");
    assertEquals(Vector3D.ZERO, snapshot.thrust());
  }

  @Test
  public void aMissionTakesOffAndItsEventsReachTheListenersAtTheEndOfTheStep() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(Pilot.onMission(new Quadcopter("q1", 1.5, 30, 0.3, DRAG, Vector3D.ZERO),
            new MissionPlan(List.of(new TakeOffStep(5)))))));
    List<SimulationEventType> heard = new ArrayList<>();
    engine.subscribe(event -> heard.add(event.type()));

    for (int i = 0; i < 1000 && !heard.contains(SimulationEventType.MISSION_COMPLETE); i++) {
      engine.step();
    }

    assertEquals(SimulationEventType.TOOK_OFF, heard.get(0), "the mission took the drone off");
    assertTrue(heard.contains(SimulationEventType.MISSION_COMPLETE), "and finished: " + heard);
    assertTrue(engine.getDrones().get(0).getPosition().z() > 4, "at its height");
  }

  @Test
  public void listenersStaySubscribedAcrossAReset() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(Pilot.onMission(new Quadcopter("q1", 1.5, 30, 0.3, DRAG, Vector3D.ZERO),
            new MissionPlan(List.of(new TakeOffStep(5)))))));
    List<SimulationEventType> heard = new ArrayList<>();
    engine.subscribe(event -> heard.add(event.type()));
    engine.step();
    engine.reset();
    heard.clear();

    engine.step();

    assertEquals(List.of(SimulationEventType.TOOK_OFF), heard, "the new drones publish to it");
  }

  @Test
  public void eventsOfAStepThatThrowsAreStillDelivered() {
    FlightController fails = new FlightController() {
      @Override
      public ControlCommand decide(Drone drone, double dt) {
        throw new IllegalStateException("boom");
      }

      @Override
      public boolean hasArrived(Drone drone) {
        return false;
      }
    };
    Quadcopter parked = new Quadcopter("q2", 1.5, 30, 0.3, DRAG, new Vector3D(5, 0, 0));
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(Pilot.onMission(parked, new MissionPlan(List.of(new TakeOffStep(5)))),
            new Pilot(flying("q1", new Vector3D(0, 0, 10)), fails))));
    List<SimulationEventType> heard = new ArrayList<>();
    engine.subscribe(event -> heard.add(event.type()));

    assertThrows(IllegalStateException.class, engine::step);

    assertEquals(List.of(SimulationEventType.TOOK_OFF), heard, "the take-off really happened");
    assertEquals(0, engine.getTime(), "but the clock did not move");
  }

  @Test
  public void aStepThatThrowsAfterALongStallStillDropsTheBacklog() {
    int[] calls = {0};
    FlightController failsOnce = new FlightController() {
      @Override
      public ControlCommand decide(Drone drone, double dt) {
        if (++calls[0] == 3) {
          throw new IllegalStateException("boom");
        }
        return ControlCommand.IDLE;
      }

      @Override
      public boolean hasArrived(Drone drone) {
        return false;
      }
    };
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(new Pilot(flying("q1", new Vector3D(0, 0, 1000)), failsOnce))));

    assertThrows(IllegalStateException.class, () -> engine.advance(60));

    assertEquals(1, engine.advance(0.01), "no catch-up burst afterwards");
  }

  @Test
  public void aSnapshotShowsTheTargetOfTheMissionsCurrentStep() {
    Vector3D destination = new Vector3D(20, 0, 10);
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(List.of(new Gravity()),
        List.of(Pilot.onMission(flying("q1", new Vector3D(0, 0, 10)),
            new MissionPlan(List.of(new GoToStep(destination)))))));

    engine.step();

    assertEquals(destination, engine.snapshot().drones().get(0).target());
  }

  @Test
  public void theSlowestSpeedIsAllowed() {
    SimulationEngine engine = new SimulationEngine(drop(100));
    engine.setTimeScale(SimulationEngine.MIN_TIME_SCALE);
    assertEquals(SimulationEngine.MIN_TIME_SCALE, engine.getTimeScale());
  }

  @Test
  public void theFastestSpeedIsAllowed() {
    SimulationEngine engine = new SimulationEngine(drop(100));
    engine.setTimeScale(SimulationEngine.MAX_TIME_SCALE);
    assertEquals(SimulationEngine.MAX_TIME_SCALE, engine.getTimeScale());
  }

  @Test
  public void exactlyTheMostStepsKeepsThePartOfAStepLeftOver() {
    SimulationEngine engine = new SimulationEngine(drop(100));
    engine.advance(SimulationEngine.MAX_STEPS_PER_ADVANCE * 0.01 + 0.005); // 1000.5 steps owed
    assertEquals(1, engine.advance(0.005), "the half step left over and this one make a step");
  }

  @Test
  public void theSnapshotCarriesTheWindOfTheMoment() {
    SimulationEngine engine = new SimulationEngine(SimulationEngineTest::gusty);
    for (int i = 0; i < 250; i++) {
      engine.step();
    }
    GustyWind same = new GustyWind(new Vector3D(2, 1, 0), 1.5, 0.5, 2, 42,
        new dronesimulation.model.physics.StepClock());
    Vector3D expected = new Vector3D(2, 1, 0).add(same.gustAt(engine.snapshot().time()));
    Vector3D wind = engine.snapshot().wind();
    assertEquals(expected.x(), wind.x(), 1e-12);
    assertEquals(expected.y(), wind.y(), 1e-12);
    assertEquals(expected.z(), wind.z(), 1e-12);
  }

  @Test
  public void readingTheWindForTheSnapshotDoesNotChangeTheFlight() {
    SimulationEngine watched = new SimulationEngine(SimulationEngineTest::gusty);
    SimulationEngine unwatched = new SimulationEngine(SimulationEngineTest::gusty);
    for (int i = 0; i < 300; i++) {
      watched.step();
      watched.snapshot();
      unwatched.step();
    }
    assertEquals(unwatched.snapshot().drones(), watched.snapshot().drones());
  }

  @Test
  public void aWorldWithoutDragHasCalmAirInTheSnapshot() {
    assertEquals(Vector3D.ZERO, new SimulationEngine(drop(10)).snapshot().wind());
  }

  @Test
  public void aSteadyWindIsInTheSnapshot() {
    SimulationEngine engine = new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere(),
            dronesimulation.model.physics.ConstantWind.from(
                dronesimulation.model.physics.Compass.WEST, 5))),
        List.of(new Pilot(flying("q1", new Vector3D(0, 0, 10)), NullFlightController.INSTANCE))));
    assertEquals(new Vector3D(5, 0, 0), engine.snapshot().wind());
    assertEquals(new Vector3D(5, 0, 0), engine.snapshot().drones().get(0).wind(),
        "each drone carries the wind where it flies");
  }

  @Test
  public void aDroneInCalmAirHasNoWindInItsSnapshot() {
    assertEquals(Vector3D.ZERO,
        new SimulationEngine(drop(10)).snapshot().drones().get(0).wind());
  }
}
