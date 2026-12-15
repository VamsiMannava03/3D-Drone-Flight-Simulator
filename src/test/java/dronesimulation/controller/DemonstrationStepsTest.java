package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.FlightEvent.Kind;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;

/**
 * Tests each checkable step of every {@link Demonstrations demonstration} on its own, with
 * hand-made logs: a step stays unticked one event short of what it waits for and ticks exactly
 * when that event is logged.
 */
public class DemonstrationStepsTest {

  /** A log with {@code times} copies of one drone's event. */
  private static List<FlightEvent> events(String id, Kind kind, int times) {
    List<FlightEvent> events = new ArrayList<>();
    for (int i = 0; i < times; i++) {
      events.add(new FlightEvent(i, id, kind, ""));
    }
    return events;
  }

  @SafeVarargs
  private static List<FlightEvent> log(List<FlightEvent>... parts) {
    List<FlightEvent> all = new ArrayList<>();
    for (List<FlightEvent> part : parts) {
      all.addAll(part);
    }
    return all;
  }

  /** The same event for each of the drones. */
  private static List<FlightEvent> each(List<String> ids, Kind kind, int times) {
    List<FlightEvent> all = new ArrayList<>();
    ids.forEach(id -> all.addAll(events(id, kind, times)));
    return all;
  }

  private static DroneSnapshot drone(String id, boolean active, boolean crashed, double z) {
    return new DroneSnapshot(id, "Quadcopter", crashed ? "CRASHED" : "FLYING", active, crashed,
        new Vector3D(0, 0, z), Vector3D.ZERO, Vector3D.ZERO, 0, 1, 0.3, 1.5, Vector3D.ZERO, null);
  }

  private static WorldSnapshot snapshot(List<FlightEvent> events, DroneSnapshot... drones) {
    return new WorldSnapshot(10, 1000, false, 1, List.of(drones), List.of(), events, List.of());
  }

  private static Arguments step(String name, Demonstration demo, int step, WorldSnapshot s,
      boolean ticked) {
    return Arguments.of(name, demo, step, s, ticked);
  }

  private static final List<String> Q12 = List.of("q1", "q2");
  private static final List<String> PATROL = List.of("q1", "q2", "q3", "q4");
  private static final DroneSnapshot D1_OK = drone("d1", false, false, 0);

  static Stream<Arguments> steps() {
    Demonstration m = Demonstrations.MISSION;
    Demonstration d = Demonstrations.DELIVERY;
    Demonstration w = Demonstrations.WIND;
    Demonstration c = Demonstrations.COLLISIONS;
    Demonstration b = Demonstrations.BATTERY;
    Demonstration z = Demonstrations.ZONES;
    int detour = 5; // Demonstrations.DETOUR_POINTS
    return Stream.of(
        step("mission: out after one step each", m, 1,
            snapshot(each(Q12, Kind.MISSION_STEP_DONE, 1)), false),
        step("mission: out after two steps each", m, 1,
            snapshot(each(Q12, Kind.MISSION_STEP_DONE, 2)), true),
        step("mission: out waits for q2's second step", m, 1,
            snapshot(log(events("q1", Kind.MISSION_STEP_DONE, 2),
                events("q2", Kind.MISSION_STEP_DONE, 1))), false),
        step("mission: back after three steps each", m, 2,
            snapshot(each(Q12, Kind.MISSION_STEP_DONE, 3)), false),
        step("mission: back after four steps each", m, 2,
            snapshot(each(Q12, Kind.MISSION_STEP_DONE, 4)), true),
        step("mission: back waits for q2's fourth step", m, 2,
            snapshot(log(events("q1", Kind.MISSION_STEP_DONE, 4),
                events("q2", Kind.MISSION_STEP_DONE, 3))), false),

        step("delivery: not at the shop before landing", d, 0, snapshot(List.of()), false),
        step("delivery: landed at the shop", d, 0,
            snapshot(events("d1", Kind.LANDED, 1)), true),
        step("delivery: not loaded yet", d, 1, snapshot(List.of()), false),
        step("delivery: loaded", d, 1, snapshot(events("d1", Kind.PAYLOAD_PICKED_UP, 1)), true),
        step("delivery: at the house after six steps", d, 2,
            snapshot(events("d1", Kind.MISSION_STEP_DONE, 6)), true),
        step("delivery: not at the house after five steps", d, 2,
            snapshot(events("d1", Kind.MISSION_STEP_DONE, 5)), false),
        step("delivery: no drop yet", d, 3, snapshot(List.of()), false),
        step("delivery: no low battery yet", d, 4, snapshot(List.of()), false),
        step("delivery: not heading home yet", d, 5, snapshot(List.of()), false),
        step("delivery: landed at the shop only", d, 6,
            snapshot(log(events("d1", Kind.RETURN_HOME, 1), events("d1", Kind.LANDED, 1)),
                D1_OK), false),
        step("delivery: landed twice without going home", d, 6,
            snapshot(events("d1", Kind.LANDED, 2), D1_OK), false),
        step("delivery: home and landed", d, 6,
            snapshot(log(events("d1", Kind.RETURN_HOME, 1), events("d1", Kind.LANDED, 2)),
                D1_OK), true),
        step("delivery: home and landed, but a wreck", d, 6,
            snapshot(log(events("d1", Kind.RETURN_HOME, 1), events("d1", Kind.LANDED, 2)),
                drone("d1", false, true, 0)), false),

        step("wind: first corner after one step each", w, 1,
            snapshot(each(PATROL, Kind.MISSION_STEP_DONE, 1)), false),
        step("wind: first corner after two steps each", w, 1,
            snapshot(each(PATROL, Kind.MISSION_STEP_DONE, 2)), true),
        step("wind: first corner waits for every drone", w, 1,
            snapshot(each(List.of("q1", "q2", "q3"), Kind.MISSION_STEP_DONE, 2)), false),
        step("wind: loop after four steps each", w, 2,
            snapshot(each(PATROL, Kind.MISSION_STEP_DONE, 4)), false),
        step("wind: loop after five steps each", w, 2,
            snapshot(each(PATROL, Kind.MISSION_STEP_DONE, 5)), true),
        step("wind: loop waits for every drone", w, 2,
            snapshot(each(List.of("q1", "q2", "q3"), Kind.MISSION_STEP_DONE, 5)), false),
        step("wind: landing waits for every drone", w, 3,
            snapshot(each(List.of("q1", "q2", "q3"), Kind.LANDED, 1)), false),
        step("wind: all landed", w, 3, snapshot(each(PATROL, Kind.LANDED, 1)), true),

        step("collisions: c1 not crashed yet", c, 1, snapshot(List.of()), false),
        step("collisions: wrecks still in the air", c, 2,
            snapshot(List.of(), drone("c1", false, true, 5), drone("c2", false, true, 0),
                drone("c3", false, true, 0)), false),
        step("collisions: wrecks on the ground", c, 2,
            snapshot(List.of(), drone("c1", false, true, 0), drone("c2", false, true, 0),
                drone("c3", false, true, 0)), true),
        step("collisions: one drone on the ground but not a wreck", c, 2,
            snapshot(List.of(), drone("c1", false, false, 0), drone("c2", false, true, 0),
                drone("c3", false, true, 0)), false),

        step("battery: only b1 took off", b, 0, snapshot(events("b1", Kind.TAKE_OFF, 1)),
            false),
        step("battery: no low battery yet", b, 1, snapshot(List.of()), false),
        step("battery: low battery", b, 1, snapshot(events("b1", Kind.LOW_BATTERY, 1)), true),
        step("battery: not sent home yet", b, 2, snapshot(List.of()), false),
        step("battery: sent home", b, 2, snapshot(events("b1", Kind.RETURN_HOME, 1)), true),
        step("battery: landed without being sent home", b, 3,
            snapshot(events("b1", Kind.LANDED, 1), drone("b1", false, false, 0)), false),
        step("battery: sent home and landed", b, 3,
            snapshot(log(events("b1", Kind.RETURN_HOME, 1), events("b1", Kind.LANDED, 1)),
                drone("b1", false, false, 0)), true),
        step("battery: sent home but fell", b, 3,
            snapshot(log(events("b1", Kind.RETURN_HOME, 1), events("b1", Kind.LANDED, 1)),
                drone("b1", false, true, 0)), false),
        step("battery: b2 flies but b1 is not down yet", b, 4,
            snapshot(List.of(), drone("b2", true, false, 5)), false),
        step("battery: b1 home and b2 flying", b, 4,
            snapshot(events("b1", Kind.LANDED, 1), drone("b2", true, false, 5)), true),
        step("battery: b1 home but b2 parked", b, 4,
            snapshot(events("b1", Kind.LANDED, 1), drone("b2", false, false, 0)), false),

        step("zones: west after one step each", z, 0,
            snapshot(each(List.of("z1", "z2"), Kind.MISSION_STEP_DONE, 1)), false),
        step("zones: west after two steps each", z, 0,
            snapshot(each(List.of("z1", "z2"), Kind.MISSION_STEP_DONE, 2)), true),
        step("zones: west waits for z2", z, 0,
            snapshot(log(events("z1", Kind.MISSION_STEP_DONE, 2),
                events("z2", Kind.MISSION_STEP_DONE, 1))), false),
        step("zones: north one point short", z, 1,
            snapshot(events("z1", Kind.MISSION_STEP_DONE, 2 + detour / 2)), false),
        step("zones: north reached", z, 1,
            snapshot(events("z1", Kind.MISSION_STEP_DONE, 2 + detour / 2 + 1)), true),
        step("zones: east one point short", z, 2,
            snapshot(events("z1", Kind.MISSION_STEP_DONE, 2 + detour)), false),
        step("zones: east reached", z, 2,
            snapshot(events("z1", Kind.MISSION_STEP_DONE, 3 + detour)), true),
        step("zones: z2 one step short of crossing", z, 3,
            snapshot(events("z2", Kind.MISSION_STEP_DONE, 2)), false),
        step("zones: z2 across", z, 3,
            snapshot(events("z2", Kind.MISSION_STEP_DONE, 3)), true));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("steps")
  public void eachStepTicksExactlyWhenItsEventIsLogged(String name, Demonstration demo, int step,
      WorldSnapshot snapshot, boolean ticked) {
    assertEquals(ticked, demo.steps().get(step).check().test(snapshot));
  }

  @Test
  public void freeFlightNeverReachesAnOutcomeByItself() {
    assertFalse(Demonstrations.FREE.outcomeReached(snapshot(List.of())));
  }

  @Test
  public void theBatteryDemonstrationHasNoOutcomeBeforeAnythingHappens() {
    assertFalse(Demonstrations.BATTERY.outcomeReached(snapshot(List.of())));
  }

  @Test
  public void theBatteryDemonstrationReachesItsOutcomeWhenEveryStepIsDone() {
    WorldSnapshot done = snapshot(log(events("b1", Kind.TAKE_OFF, 1),
        events("b2", Kind.TAKE_OFF, 1), events("b1", Kind.LOW_BATTERY, 1),
        events("b1", Kind.RETURN_HOME, 1), events("b1", Kind.LANDED, 1)),
        drone("b1", false, false, 0), drone("b2", true, false, 10));
    assertTrue(Demonstrations.BATTERY.outcomeReached(done));
  }
}
