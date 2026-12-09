package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import org.junit.jupiter.api.Test;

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
  public void needsAnEngine() {
    assertThrows(NullPointerException.class, () -> new HoverFacade(null));
  }

  @Test
  public void reportTellsHowTheFlightsWent() {
    hover.advance(1);

    assertEquals(1, hover.report().time(), 1e-9);
    assertEquals(4, hover.report().drones().size());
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
  public void loadStartsANewRunWithTheSameSpeedAndPause() {
    hover.setSpeed(2);
    hover.togglePause();
    hover.stepOnce();

    WorldSnapshot fresh = hover.load(DemoScenario.factory(7, 0));

    assertEquals(0, fresh.steps());
    assertEquals(2, fresh.timeScale());
    assertTrue(fresh.paused());
  }
}
