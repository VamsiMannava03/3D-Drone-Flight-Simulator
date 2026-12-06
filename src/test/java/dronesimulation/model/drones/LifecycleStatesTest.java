package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * Tests for the lifecycle states: {@link IdleState}, {@link TakingOffState}, {@link FlyingState},
 * {@link LandingState}, {@link LandedState} and {@link CrashedState}.
 */
public class LifecycleStatesTest {

  private static final DroneState IDLE = IdleState.INSTANCE;
  private static final DroneState TAKING_OFF = TakingOffState.INSTANCE;
  private static final DroneState FLYING = FlyingState.INSTANCE;
  private static final DroneState LANDING = LandingState.INSTANCE;
  private static final DroneState LANDED = LandedState.INSTANCE;
  private static final DroneState CRASHED = CrashedState.INSTANCE;

  @Test
  public void hasNames() {
    assertEquals("IDLE", IDLE.name());
    assertEquals("TAKING_OFF", TAKING_OFF.name());
    assertEquals("FLYING", FLYING.name());
    assertEquals("LANDING", LANDING.name());
    assertEquals("LANDED", LANDED.name());
    assertEquals("CRASHED", CRASHED.name());
    assertEquals("FLYING", FLYING.toString());
  }

  @Test
  public void followsAFullFlight() {
    DroneState state = IDLE.takeOff().climbComplete().land().touchDown().takeOff();
    assertSame(TAKING_OFF, state);
  }

  @Test
  public void allowedTransitions() {
    assertSame(TAKING_OFF, IDLE.takeOff());
    assertSame(FLYING, TAKING_OFF.climbComplete());
    assertSame(LANDING, TAKING_OFF.land());
    assertSame(LANDING, FLYING.land());
    assertSame(LANDED, LANDING.touchDown());
    assertSame(TAKING_OFF, LANDED.takeOff());
  }

  @Test
  public void everyStateButCrashedCanCrash() {
    for (DroneState state : new DroneState[] {IDLE, TAKING_OFF, FLYING, LANDING, LANDED}) {
      assertSame(CRASHED, state.crash());
    }
  }

  @Test
  public void rejectsIllegalTransitions() {
    assertRejected(IDLE, DroneState::climbComplete, DroneState::land, DroneState::touchDown);
    assertRejected(TAKING_OFF, DroneState::takeOff, DroneState::touchDown);
    assertRejected(FLYING, DroneState::takeOff, DroneState::climbComplete, DroneState::touchDown);
    assertRejected(LANDING, DroneState::takeOff, DroneState::climbComplete, DroneState::land);
    assertRejected(LANDED, DroneState::climbComplete, DroneState::land, DroneState::touchDown);
    assertRejected(CRASHED, DroneState::takeOff, DroneState::climbComplete, DroneState::land,
        DroneState::touchDown, DroneState::crash);
  }

  @Test
  public void errorNamesTheActionAndState() {
    IllegalStateException e = assertThrows(IllegalStateException.class, CRASHED::takeOff);
    assertEquals("Cannot take off while CRASHED", e.getMessage());
  }

  @SafeVarargs
  private static void assertRejected(DroneState state, UnaryOperator<DroneState>... actions) {
    for (UnaryOperator<DroneState> action : actions) {
      assertThrows(IllegalStateException.class, () -> action.apply(state));
    }
  }
}
