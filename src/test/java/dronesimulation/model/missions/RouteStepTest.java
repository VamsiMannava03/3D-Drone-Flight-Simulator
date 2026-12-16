package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Tests for {@link RouteStep}. */
public class RouteStepTest {

  private static final List<Vector3D> WAY = List.of(new Vector3D(0, 0, 10),
      new Vector3D(10, 0, 10), new Vector3D(20, 0, 10));

  private static Drone quadAt(Vector3D position) {
    Drone drone = new DroneBuilder(DroneType.QUADCOPTER, "q").position(position).build();
    drone.takeOff();
    drone.climbComplete();
    return drone;
  }

  @Test
  public void keepsItsPointsAndNamesItsGoal() {
    List<Vector3D> points = new ArrayList<>(WAY);
    RouteStep step = new RouteStep(points, "hospital");
    points.clear();
    assertEquals(WAY, step.getPoints(), "a copy");
    assertEquals(new Vector3D(20, 0, 10), step.getTarget());
    assertEquals("hospital", step.getAround());
    assertEquals(0, step.getNext());
  }

  @Test
  public void movesOnToTheNextPointWhenCloseWithoutStopping() {
    RouteStep step = new RouteStep(WAY, "hospital");
    Drone drone = quadAt(new Vector3D(0.5, 0, 10)); // within the pass distance of the first
    step.start(drone);
    step.controller().decide(drone, 0.01);
    assertEquals(1, step.getNext());
    assertFalse(step.isComplete(drone));
    assertEquals(Optional.of(new Vector3D(20, 0, 10)), step.controller().target(),
        "the goal is what is shown");
  }

  @Test
  public void startsItselfIfItsControllerIsUsedFirst() {
    RouteStep step = new RouteStep(WAY, "hospital");
    Drone drone = quadAt(new Vector3D(-20, 0, 10));
    assertTrue(step.controller().decide(drone, 0.01).throttle() > 0);
    assertEquals(0, step.getNext());
  }

  @Test
  public void isCompleteOnlyOnceItHasArrivedAtTheGoal() {
    RouteStep step = new RouteStep(WAY, "hospital");
    Drone drone = quadAt(new Vector3D(20, 0, 10)); // sits on the goal, still
    assertFalse(step.isComplete(drone), "not started");
    step.start(drone);
    assertFalse(step.isComplete(drone), "still heading for the first point");
    step.controller().decide(drone, 0.01);
    assertFalse(step.isComplete(drone), "the first point is far off");
    RouteStep single = new RouteStep(List.of(new Vector3D(20, 0, 10)), "hospital");
    single.start(drone);
    assertTrue(single.isComplete(drone));
    assertTrue(single.controller().hasArrived(drone));
    single.controller().reset();
  }

  @Test
  public void aPlaneCannotFlyIt() {
    RouteStep step = new RouteStep(WAY, "hospital");
    assertTrue(step.isValidFor(new DroneBuilder(DroneType.QUADCOPTER, "q").build()));
    assertFalse(step.isValidFor(new DroneBuilder(DroneType.FIXED_WING, "p").build()));
  }

  @Test
  public void copiesFreshAndDoesNothingOnExecute() {
    RouteStep step = new RouteStep(WAY, "hospital");
    Drone drone = quadAt(new Vector3D(0.5, 0, 10));
    step.start(drone);
    step.controller().decide(drone, 0.01);
    step.execute(drone, 0.01);
    RouteStep copy = (RouteStep) step.copy();
    assertNotSame(step, copy);
    assertEquals(WAY, copy.getPoints());
    assertEquals(0, copy.getNext());
    new RouteStep(WAY, "hospital").controller().reset(); // nothing to reset before it starts
  }

  @Test
  public void rejectsBadPoints() {
    assertThrows(IllegalArgumentException.class, () -> new RouteStep(List.of(), "zone"));
    assertThrows(IllegalArgumentException.class,
        () -> new RouteStep(List.of(new Vector3D(0, 0, -1)), "zone"));
    assertThrows(NullPointerException.class, () -> new RouteStep(null, "zone"));
    assertThrows(NullPointerException.class, () -> new RouteStep(WAY, null));
  }
}
