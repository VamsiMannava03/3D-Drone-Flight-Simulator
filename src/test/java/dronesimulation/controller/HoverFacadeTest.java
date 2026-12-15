package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.Pilot;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.events.SimulationEvent;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.missions.LandStep;

/** Tests for {@link HoverFacade}. */
public class HoverFacadeTest {

  private final HoverFacade hover =
      new HoverFacade(new SimulationEngine(DemoScenario.factory(DemoScenario.DEFAULT_SEED)));

  @Test
  public void advanceRunsTheSimulationAndReturnsTheSnapshot() {
    WorldSnapshot snapshot = hover.advance(0.5);

    assertEquals(50, snapshot.steps());
    assertEquals(snapshot, hover.snapshot());
  }

  @Test
  public void togglePausePausesAndResumes() {
    assertTrue(hover.togglePause());
    assertEquals(0, hover.advance(1).steps(), "paused: nothing moves");
    assertEquals(1, hover.stepOnce().steps(), "a single step still runs");

    assertFalse(hover.togglePause());
    assertEquals(11, hover.advance(0.1).steps());
  }

  @Test
  public void resetGoesBackToTheStart() {
    hover.advance(2);

    WorldSnapshot fresh = hover.reset();

    assertEquals(0, fresh.time());
    assertEquals(hover.snapshot().drones(), fresh.drones());
  }

  @Test
  public void setSpeedChangesHowFastTimePasses() {
    hover.setSpeed(4);

    assertEquals(40, hover.advance(0.1).steps());
    assertEquals(4, hover.snapshot().timeScale());
    assertThrows(IllegalArgumentException.class, () -> hover.setSpeed(100));
  }

  @Test
  public void subscribedListenersHearTheEventsOfEachStep() {
    HoverFacade onMission = new HoverFacade(new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity()), List.of(Pilot.onMission(
            new Quadcopter("q1", 1.5, 30, 0.3, new DragArea(0.02, 0.05), Vector3D.ZERO),
            new MissionPlan(List.of(new TakeOffStep(5))))))));
    List<SimulationEvent> heard = new ArrayList<>();
    onMission.subscribe(heard::add);

    onMission.stepOnce();

    assertEquals(1, heard.size());
    assertEquals(SimulationEventType.TOOK_OFF, heard.get(0).type());
    assertEquals("q1", heard.get(0).droneId());
    assertThrows(NullPointerException.class, () -> hover.subscribe(null));
  }

  @Test
  public void listenersKeepHearingAfterANewRunIsLoaded() {
    List<SimulationEvent> heard = new ArrayList<>();
    hover.subscribe(heard::add);

    hover.load(clock -> new Scenario(List.of(new Gravity()), List.of(Pilot.onMission(
        new Quadcopter("q9", 1.5, 30, 0.3, new DragArea(0.02, 0.05), Vector3D.ZERO),
        new MissionPlan(List.of(new TakeOffStep(5)))))));
    hover.stepOnce();

    assertEquals("q9", heard.get(0).droneId(), "the new run's take-off was heard");
  }

  @Test
  public void needsAnEngine() {
    assertThrows(NullPointerException.class, () -> new HoverFacade(null));
  }

  @Test
  public void reportTellsHowTheFlightsWent() {
    hover.advance(1);

    assertEquals(1, hover.report().time(), 1e-9);
    assertEquals(5, hover.report().drones().size());
    assertFalse(hover.report().finished());
  }

  @Test
  public void flyToAndSeekReachTheEngine() {
    hover.advance(1);
    assertTrue(hover.flyTo("q1", new Vector3D(0, 0, 20)));

    WorldSnapshot back = hover.seek(0.5);

    assertEquals(50, back.steps());
    assertEquals(new Vector3D(0, 0, 20), hover.seek(2).drones().get(0).target());
  }

  @Test
  public void missionsAreCheckedAndFlownThroughTheEngine() {
    // the demo's drones start in the air, so they cannot take off
    assertEquals(1, hover.checkMission("q1", new MissionPlan(List.of(new TakeOffStep(5)))).size());
    MissionPlan goThere = new MissionPlan(List.of(new GoToStep(new Vector3D(0, 0, 20))));
    assertEquals(List.of(), hover.checkMission("q1", goThere));

    hover.flyMission("q1", goThere);

    assertEquals(FlightEvent.Kind.ORDERED, hover.advance(0.1).events().get(0).kind());
    assertThrows(IllegalArgumentException.class,
        () -> hover.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(5)))));
  }

  @Test
  public void loadStartsANewRunWithTheSameSpeedAndPause() {
    hover.setSpeed(2);
    hover.togglePause();
    hover.stepOnce();

    WorldSnapshot fresh = hover.load(DemoScenario.factory(7, 0));

    assertEquals(0, fresh.steps());
    assertEquals(2, fresh.timeScale());
    assertTrue(fresh.paused());
  }

  @Test
  public void aParkedDroneCannotBeSentSomewhere() {
    HoverFacade parked = new HoverFacade(new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity()), List.of(new Pilot(new Quadcopter("q1", 1.5, 30, 0.3,
            new DragArea(0.02, 0.05), Vector3D.ZERO), NullFlightController.INSTANCE)))));
    assertFalse(parked.flyTo("q1", new Vector3D(5, 5, 10)));
  }

  /** A parked quadcopter, sent on a hop at 0.5 s, run to 6 s. */
  private static HoverFacade hopAtHalfASecond() {
    HoverFacade parked = new HoverFacade(new SimulationEngine(clock -> new Scenario(
        List.of(new Gravity()), List.of(new Pilot(new Quadcopter("q1", 1.5, 30, 0.3,
            new DragArea(0.02, 0.05), Vector3D.ZERO), NullFlightController.INSTANCE)))));
    for (int i = 0; i < 50; i++) {
      parked.stepOnce();
    }
    parked.flyMission("q1", new MissionPlan(List.of(new TakeOffStep(5), new LandStep())));
    for (int i = 0; i < 550; i++) {
      parked.stepOnce();
    }
    return parked;
  }

  @Test
  public void aRerunGoesBackToTheStart() {
    HoverFacade hover = hopAtHalfASecond();
    assertEquals(0, hover.rerun().time());
  }

  @Test
  public void aRerunGivesTheUsersOrdersAgainSoTheRunIsTheSame() {
    HoverFacade hover = hopAtHalfASecond();
    List<FlightEvent> first = hover.snapshot().events();
    hover.rerun();
    for (int i = 0; i < 600; i++) {
      hover.stepOnce();
    }
    assertEquals(first, hover.snapshot().events());
  }
}
