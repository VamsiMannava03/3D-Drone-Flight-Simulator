package dronesimulation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.Wind.Gusts;
import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.GustyWind;
import org.junit.jupiter.api.Test;

/** Tests for {@link Wind}. */
public class WindTest {

  private static final Wind USE_CASE = new Wind(5, Compass.WEST, Gusts.LIGHT);

  @Test
  public void rejectsANegativeSpeed() {
    assertThrows(IllegalArgumentException.class, () -> new Wind(-0.01, Compass.WEST, Gusts.NONE));
  }

  @Test
  public void rejectsASpeedAboveTheMost() {
    assertThrows(IllegalArgumentException.class,
        () -> new Wind(Math.nextUp(Wind.MAX_SPEED), Compass.WEST, Gusts.NONE));
  }

  @Test
  public void rejectsASpeedThatIsNotANumber() {
    assertThrows(IllegalArgumentException.class,
        () -> new Wind(Double.NaN, Compass.WEST, Gusts.NONE));
  }

  @Test
  public void acceptsStillAir() {
    assertEquals(0, new Wind(0, Compass.WEST, Gusts.NONE).speed());
  }

  @Test
  public void acceptsTheStrongestWind() {
    assertEquals(Wind.MAX_SPEED, new Wind(Wind.MAX_SPEED, Compass.WEST, Gusts.NONE).speed());
  }

  @Test
  public void rejectsNoDirection() {
    assertThrows(NullPointerException.class, () -> new Wind(5, null, Gusts.NONE));
  }

  @Test
  public void rejectsNoGusts() {
    assertThrows(NullPointerException.class, () -> new Wind(5, Compass.WEST, null));
  }

  @Test
  public void aWestWindBlowsTowardTheEast() {
    GustyWind field = new Wind(5, Compass.WEST, Gusts.NONE).field(1, () -> 0);
    assertEquals(new Vector3D(5, 0, 0), field.airVelocityAt(new Vector3D(0, 0, 50)));
  }

  @Test
  public void aNorthWindBlowsTowardTheSouth() {
    GustyWind field = new Wind(5, Compass.NORTH, Gusts.NONE).field(1, () -> 0);
    assertEquals(new Vector3D(0, -5, 0), field.airVelocityAt(new Vector3D(0, 0, 50)));
  }

  @Test
  public void theFieldHasTheChosenGustStrengthSideways() {
    assertEquals(Gusts.LIGHT.horizontal(), USE_CASE.field(1, () -> 0).getHorizontalIntensity());
  }

  @Test
  public void theFieldHasTheChosenGustStrengthUpAndDown() {
    assertEquals(Gusts.LIGHT.vertical(), USE_CASE.field(1, () -> 0).getVerticalIntensity());
  }

  @Test
  public void theFieldUsesTheSeed() {
    assertEquals(7, USE_CASE.field(7, () -> 0).getSeed());
  }

  @Test
  public void gustsGetStrongerFromLightToStrong() {
    assertTrue(Gusts.NONE.horizontal() < Gusts.LIGHT.horizontal()
        && Gusts.LIGHT.horizontal() < Gusts.MODERATE.horizontal()
        && Gusts.MODERATE.horizontal() < Gusts.STRONG.horizontal());
  }

  @Test
  public void aSteadyWindIsNotGusty() {
    assertFalse(USE_CASE.withGusts(Gusts.NONE).gusty());
  }

  @Test
  public void aWindWithLightGustsIsGusty() {
    assertTrue(USE_CASE.gusty());
  }

  @Test
  public void withSpeedKeepsTheDirectionAndGusts() {
    assertEquals(new Wind(8, Compass.WEST, Gusts.LIGHT), USE_CASE.withSpeed(8));
  }

  @Test
  public void withFromKeepsTheSpeedAndGusts() {
    assertEquals(new Wind(5, Compass.NORTH_EAST, Gusts.LIGHT), USE_CASE.withFrom(Compass.NORTH_EAST));
  }

  @Test
  public void withGustsKeepsTheSpeedAndDirection() {
    assertEquals(new Wind(5, Compass.WEST, Gusts.STRONG), USE_CASE.withGusts(Gusts.STRONG));
  }

  @Test
  public void describesTheUseCaseWind() {
    assertEquals("5.0 m/s from the west, light gusts", USE_CASE.describe());
  }

  @Test
  public void describesCalmAir() {
    assertEquals("calm", Wind.CALM.describe());
  }

  @Test
  public void describesGustsWithNoSteadyWind() {
    assertEquals("no steady wind, strong gusts", Wind.CALM.withGusts(Gusts.STRONG).describe());
  }

  @Test
  public void namesADiagonalDirectionWithAHyphen() {
    assertEquals("north-west", Wind.directionName(Compass.NORTH_WEST));
  }

  @Test
  public void findsADirectionByNameInAnyCase() {
    assertEquals(Compass.SOUTH_EAST, Wind.direction("South-East"));
  }

  @Test
  public void findsADirectionWrittenWithAnUnderscore() {
    assertEquals(Compass.SOUTH_EAST, Wind.direction("south_east"));
  }

  @Test
  public void rejectsAnUnknownDirection() {
    assertThrows(IllegalArgumentException.class, () -> Wind.direction("up"));
  }

  @Test
  public void findsGustsByNameInAnyCase() {
    assertEquals(Gusts.MODERATE, Gusts.named("Moderate"));
  }

  @Test
  public void rejectsUnknownGusts() {
    assertThrows(IllegalArgumentException.class, () -> Gusts.named("gale"));
  }
}
