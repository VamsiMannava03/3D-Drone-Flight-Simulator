package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Wing;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link FixedWing}.
 */
public class FixedWingTest {

  private static final Vector3D EAST = new Vector3D(1, 0, 0);

  private final FixedWing plane = assertInstanceOf(FixedWing.class,
      new DroneBuilder(DroneType.FIXED_WING, "p1").position(new Vector3D(0, 0, 0)).build());

  @Test
  public void theBuilderMakesOneWithTheTypesDefaults() {
    assertEquals(DroneType.FIXED_WING.wing(), plane.getWing());
    assertEquals(DroneType.FIXED_WING.mass(), plane.getMass());
    assertEquals(DroneType.FIXED_WING.maxThrust(), plane.getMaxThrust());
    assertTrue(plane.getWing().hasLift());
  }

  @Test
  public void startsIdleWithItsNoseEast() {
    assertTrue(plane.getState() == IdleState.INSTANCE);
    assertEquals(EAST, plane.getThrustDirection());
    assertEquals(EAST, plane.getNoseDirection());
  }

  @Test
  public void takesOffByCatapultThoughItsThrustCannotLiftIt() {
    assertTrue(plane.getMaxThrust() < plane.getMass() * 9.81);

    plane.takeOff();

    assertTrue(plane.isTakingOff());
    assertEquals(new Vector3D(15, 0, 0), plane.getVelocity(), "15 m/s, 1.56 stall speeds");
  }

  @Test
  public void launchesAlongTheLevelPartOfItsNose() {
    plane.setThrustDirection(new Vector3D(0, 3, 4));

    plane.takeOff();

    assertEquals(new Vector3D(0, FixedWing.LAUNCH_SPEED, 0), plane.getVelocity());
    assertEquals(new Vector3D(0, 1, 0), plane.getNoseDirection());
  }

  @Test
  public void aNoseStraightUpLaunchesEast() {
    plane.setThrustDirection(Vector3D.UP);

    plane.takeOff();

    assertEquals(EAST.scale(FixedWing.LAUNCH_SPEED), plane.getVelocity());
  }

  @Test
  public void aCrashedPlaneCannotLaunch() {
    plane.takeOff();
    plane.crash();
    Vector3D before = plane.getVelocity();

    assertThrows(IllegalStateException.class, plane::takeOff);
    assertEquals(before, plane.getVelocity());
  }

  @Test
  public void needsAWingThatGivesLift() {
    DragArea drag = new DragArea(0.012, 0.02);
    assertThrows(NullPointerException.class, () -> new FixedWing("p", 2, 12, 0.67, drag, null,
        new Battery(50, 200), Vector3D.ZERO));
    assertThrows(IllegalArgumentException.class, () -> new FixedWing("p", 2, 12, 0.67, drag,
        Wing.NONE, new Battery(50, 200), Vector3D.ZERO));
  }
}
