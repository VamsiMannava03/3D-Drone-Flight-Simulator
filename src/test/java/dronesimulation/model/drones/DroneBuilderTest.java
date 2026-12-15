package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.DragArea;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link DroneBuilder}.
 */
public class DroneBuilderTest {

  private static final double EPS = 1e-12;

  @Test
  public void usesTheTypeDefaults() {
    Drone drone = new DroneBuilder(DroneType.HEXACOPTER, "h1").build();
    assertInstanceOf(Hexacopter.class, drone);
    assertEquals("h1", drone.getId());
    assertEquals(DroneType.HEXACOPTER.mass(), drone.getMass(), 0);
    assertEquals(DroneType.HEXACOPTER.maxThrust(), drone.getMaxThrust(), 0);
    assertEquals(DroneType.HEXACOPTER.radius(), drone.getRadius(), 0);
    assertSame(DroneType.HEXACOPTER.dragArea(), drone.getDragArea());
    assertEquals(Vector3D.ZERO, drone.getPosition());
    assertEquals(1.0, drone.getBatteryLevel(), 0);
  }

  @Test
  public void overridesEveryValue() {
    DragArea drag = DragArea.uniform(0.1);
    Drone drone = new DroneBuilder(DroneType.QUADCOPTER, "q1")
        .mass(2).maxThrust(40).radius(0.5).dragArea(drag)
        .battery(1, 360).position(new Vector3D(1, 2, 3))
        .build();
    assertInstanceOf(Quadcopter.class, drone);
    assertEquals(2, drone.getMass(), 0);
    assertEquals(40, drone.getMaxThrust(), 0);
    assertEquals(1, drone.getBatteryCapacity(), 0);
    assertEquals(0.5, drone.getRadius(), 0);
    assertSame(drag, drone.getDragArea());
    assertEquals(new Vector3D(1, 2, 3), drone.getPosition());
    // 1 Wh at 360 W lasts 10 s at full throttle.
    drone.takeOff();
    drone.setThrottle(1);
    drone.update(1);
    assertEquals(0.9, drone.getBatteryLevel(), EPS);
  }

  @Test
  public void eachBuildIsANewDroneWithItsOwnBattery() {
    DroneBuilder builder = new DroneBuilder(DroneType.QUADCOPTER, "q1");
    Drone first = builder.build();
    first.takeOff();
    first.setThrottle(1);
    first.update(60);
    Drone second = builder.build();
    assertNotSame(first, second);
    assertEquals(1.0, second.getBatteryLevel(), 0);
  }

  @Test
  public void rejectsInvalidValuesWhenBuilt() {
    assertThrows(NullPointerException.class, () -> new DroneBuilder(null, "q"));
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "q").mass(-1).build());
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, " ").build());
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "q").battery(0, 1).build());
    assertThrows(NullPointerException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "q").position(null).build());
  }

  @Test
  public void buildsADroneWithAPartlyChargedBattery() {
    assertEquals(1, new DroneBuilder(DroneType.QUADCOPTER, "q").build().getBatteryLevel(), 0);
    Drone half = new DroneBuilder(DroneType.QUADCOPTER, "q").charge(0.5).build();
    assertEquals(0.5, half.getBatteryLevel(), 1e-12);
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "q").charge(2).build());
  }
}
