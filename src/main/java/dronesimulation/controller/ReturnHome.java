package dronesimulation.controller;

import dronesimulation.model.engine.Scenario;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.model.physics.StepClock;
import java.util.Objects;
import java.util.function.Function;

/**
 * The return-home policy as a setting the user can switch (FR16): when it is on, a drone on a
 * mission whose battery runs low abandons the mission and flies home by itself; when it is off,
 * it carries on until its battery runs flat.
 */
public final class ReturnHome {

  /**
   * The height in m a drone climbs to before flying home, when the scenario does not set its
   * own: above the houses of the town.
   */
  public static final double DEFAULT_HEIGHT = 15;

  private ReturnHome() {
  }

  /**
   * Says whether a scenario sends its drones home on low battery.
   *
   * @param factory the scenario's factory; it is called once, with a clock of its own
   * @return true if the policy is on
   * @throws NullPointerException if the factory is {@code null}
   */
  public static boolean isOn(Function<SimulationClock, Scenario> factory) {
    Objects.requireNonNull(factory, "factory must not be null");
    return factory.apply(new StepClock()).returnHomeHeight() > 0;
  }

  /**
   * Decorates a scenario factory with the policy switched on or off. Switched on, it keeps the
   * scenario's own safe height, or uses {@link #DEFAULT_HEIGHT} if it had none.
   *
   * @param base the scenario's factory
   * @param on whether drones are sent home on low battery
   * @return the factory with the setting
   * @throws NullPointerException if the factory is {@code null}
   */
  public static Function<SimulationClock, Scenario> set(Function<SimulationClock, Scenario> base,
      boolean on) {
    Objects.requireNonNull(base, "base must not be null");
    return clock -> {
      Scenario scenario = base.apply(clock);
      double height = !on ? 0
          : scenario.returnHomeHeight() > 0 ? scenario.returnHomeHeight() : DEFAULT_HEIGHT;
      return new Scenario(scenario.forces(), scenario.pilots(), scenario.obstacles(),
          scenario.zones(), height);
    };
  }
}
