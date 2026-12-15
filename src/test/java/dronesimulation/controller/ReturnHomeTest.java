package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StepClock;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** Tests for {@link ReturnHome}, the return-home policy as a switch (FR16). */
public class ReturnHomeTest {

  private static final Function<SimulationClock, Scenario> DELIVERY =
      Demonstrations.DELIVERY.factory(DemoScenario.DEFAULT_SEED, Demonstrations.DELIVERY_WIND);
  private static final Function<SimulationClock, Scenario> MISSION =
      Demonstrations.MISSION.factory(DemoScenario.DEFAULT_SEED, Wind.CALM);

  private static double height(Function<SimulationClock, Scenario> factory) {
    return factory.apply(new StepClock()).returnHomeHeight();
  }

  @Test
  public void saysWhetherAScenarioSendsDronesHome() {
    assertTrue(ReturnHome.isOn(DELIVERY));
    assertFalse(ReturnHome.isOn(MISSION));
  }

  @Test
  public void switchedOnItKeepsTheScenariosOwnHeightOrUsesTheDefault() {
    assertEquals(Demonstrations.DELIVERY_HOME_HEIGHT, height(ReturnHome.set(DELIVERY, true)), 0);
    assertEquals(ReturnHome.DEFAULT_HEIGHT, height(ReturnHome.set(MISSION, true)), 0);
  }

  @Test
  public void switchedOffNoDroneIsSentHome() {
    assertEquals(0, height(ReturnHome.set(DELIVERY, false)), 0);
    assertEquals(0, height(ReturnHome.set(MISSION, false)), 0);
  }

  @Test
  public void theRestOfTheScenarioIsKept() {
    Scenario before = DELIVERY.apply(new StepClock());
    Scenario after = ReturnHome.set(DELIVERY, false).apply(new StepClock());
    assertEquals(before.obstacles(), after.obstacles());
    assertEquals(before.zones(), after.zones());
    assertEquals(before.pilots().size(), after.pilots().size());
    assertEquals(before.forces().size(), after.forces().size());
  }

  @Test
  public void withItOffTheDeliveryDroneFliesOnUntilItsBatteryRunsFlat() {
    SimulationEngine engine = new SimulationEngine(ReturnHome.set(DELIVERY, false));
    for (int step = 0; step < 12_000 && !engine.report().finished(); step++) {
      engine.step();
    }
    assertTrue(engine.getEvents().stream()
        .anyMatch(e -> e.kind() == FlightEvent.Kind.LOW_BATTERY));
    assertTrue(engine.getEvents().stream()
        .noneMatch(e -> e.kind() == FlightEvent.Kind.RETURN_HOME));
  }

  @Test
  public void needsAFactory() {
    assertThrows(NullPointerException.class, () -> ReturnHome.isOn(null));
    assertThrows(NullPointerException.class, () -> ReturnHome.set(null, true));
  }
}
