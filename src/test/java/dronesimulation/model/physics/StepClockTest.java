package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link StepClock}.
 */
public class StepClockTest {

  @Test
  public void startsAtZero() {
    StepClock clock = new StepClock();

    assertEquals(0, clock.now(), 0);
    assertEquals(0, clock.getStepCount());
    assertEquals(PhysicsConstants.TIME_STEP, clock.getTimeStep(), 0);
  }

  @Test
  public void hundredStepsAreExactlyOneSecond() {
    StepClock clock = new StepClock();
    for (int i = 0; i < 100; i++) {
      clock.advance();
    }

    assertEquals(100, clock.getStepCount());
    assertEquals(1.0, clock.now(), 0);
  }

  @Test
  public void addingTheStepRepeatedlyWouldDrift() {
    // Why the clock multiplies instead of adding: the sum of 100 x 0.01 is not exactly 1.0
    double sum = 0;
    for (int i = 0; i < 100; i++) {
      sum += 0.01;
    }

    assertNotEquals(1.0, sum);
  }

  @Test
  public void resetGoesBackToZero() {
    StepClock clock = new StepClock();
    clock.advance();
    clock.advance();

    clock.reset();

    assertEquals(0, clock.now(), 0);
    assertEquals(0, clock.getStepCount());
  }

  @Test
  public void usesACustomStep() {
    StepClock clock = new StepClock(0.5);
    clock.advance();
    clock.advance();
    clock.advance();

    assertEquals(1.5, clock.now(), 0);
  }

  @Test
  public void rejectsAStepThatIsNotPositiveAndFinite() {
    assertThrows(IllegalArgumentException.class, () -> new StepClock(0));
    assertThrows(IllegalArgumentException.class, () -> new StepClock(-0.01));
    assertThrows(IllegalArgumentException.class, () -> new StepClock(Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> new StepClock(Double.POSITIVE_INFINITY));
  }
}
