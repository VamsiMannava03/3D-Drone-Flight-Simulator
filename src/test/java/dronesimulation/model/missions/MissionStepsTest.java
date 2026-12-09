package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Payload;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link TakeOffStep}, {@link GoToStep}, {@link HoverStep}, {@link DropPayloadStep} and
 * {@link LandStep}, flown through real physics with {@link Flight}.
 */
public class MissionStepsTest {

  private static Drone quad() {
    return new DroneBuilder(DroneType.QUADCOPTER, "q").build();
  }

  @Test
  public void takeOffClimbsToTheAltitudeThenFlies() {
    Flight flight = new Flight(new TakeOffStep(10));
    flight.fly(30);
    assertTrue(flight.runner.isComplete());
    assertEquals("FLYING", flight.drone.getState().name());
    assertEquals(10, flight.drone.getPosition().z(), TakeOffStep.TOLERANCE);
    assertEquals(1, flight.drone.getPosition().x(), 0.1);
  }

  @Test
  public void goToArrivesAtThePoint() {
    Vector3D target = new Vector3D(8, -3, 12);
    Flight flight = new Flight(new TakeOffStep(10), new GoToStep(target));
    flight.fly(60);
    assertTrue(flight.runner.isComplete());
    assertTrue(flight.drone.getPosition().subtract(target).magnitude() <= 0.5);
  }

  @Test
  public void hoverHoldsForItsDuration() {
    Flight climb = new Flight(new TakeOffStep(10));
    double climbTime = climb.fly(30);
    Flight flight = new Flight(new TakeOffStep(10), new HoverStep(5));
    double total = flight.fly(60);
    assertEquals(climbTime + 5, total, 2 * Flight.DT);
    assertEquals(10, flight.drone.getPosition().z(), TakeOffStep.TOLERANCE);
  }

  @Test
  public void dropReleasesThePayload() {
    Drone drone = quad();
    drone.attachPayload(new Payload(0.5));
    Flight flight = new Flight(drone, new TakeOffStep(5), new DropPayloadStep(), new HoverStep(1));
    flight.fly(30);
    assertTrue(flight.drone.getPayload().isEmpty());
    assertEquals(DroneType.QUADCOPTER.mass(), flight.drone.getMass(), 0);
  }

  @Test
  public void landTouchesDownGently() {
    Flight flight = new Flight(new TakeOffStep(10), new LandStep());
    flight.fly(60);
    assertTrue(flight.runner.isComplete());
    assertTrue(flight.drone.isLanded());
    assertTrue(flight.touchdownSpeed() < 3, "touched down at " + flight.touchdownSpeed());
  }

  @Test
  public void fullMissionWithPayload() {
    Drone drone = quad();
    drone.attachPayload(new Payload(0.5));
    Flight flight = new Flight(drone,
        new TakeOffStep(15), new GoToStep(new Vector3D(10, 0, 15)),
        new GoToStep(new Vector3D(10, 10, 15)), new DropPayloadStep(), new HoverStep(10),
        new GoToStep(new Vector3D(0, 0, 15)), new LandStep());
    flight.fly(300);
    assertTrue(flight.runner.isComplete());
    assertTrue(flight.drone.isLanded());
    assertTrue(flight.drone.getPayload().isEmpty());
    assertTrue(flight.drone.getPosition().subtract(Vector3D.ZERO).magnitude() < 0.6);
  }

  @Test
  public void reusedStepsFlyTheSameWayAgain() {
    MissionStep[] steps = {new TakeOffStep(5), new GoToStep(new Vector3D(20, 2, 5)),
        new HoverStep(0.5)};
    Flight first = new Flight(steps);
    double firstTime = first.fly(60);
    Flight second = new Flight(steps);
    double secondTime = second.fly(60);
    assertEquals(firstTime, secondTime, 0);
    assertEquals(first.drone.getPosition(), second.drone.getPosition());
    assertEquals("FLYING", second.drone.getState().name());
  }

  @Test
  public void aCrashEndsTheMission() {
    Drone weak = new DroneBuilder(DroneType.QUADCOPTER, "w").battery(0.5, 300).build();
    Flight flight = new Flight(weak, new TakeOffStep(10), new HoverStep(30), new LandStep());
    flight.fly(120);
    assertTrue(weak.isCrashed());
    assertTrue(flight.runner.isAborted());
  }

  @Test
  public void controllersAreNullUntilStarted() {
    assertSame(NullFlightController.INSTANCE, new TakeOffStep(1).controller());
    assertSame(NullFlightController.INSTANCE, new HoverStep(1).controller());
    assertSame(NullFlightController.INSTANCE, new DropPayloadStep().controller());
    assertSame(NullFlightController.INSTANCE, new LandStep().controller());
    assertSame(NullFlightController.INSTANCE, new GoToStep(Vector3D.UP).controller());
  }

  @Test
  public void validity() {
    Drone drone = quad();
    assertTrue(new TakeOffStep(1).isValidFor(drone));
    assertFalse(new DropPayloadStep().isValidFor(drone));
    drone.attachPayload(new Payload(100));
    assertFalse(new TakeOffStep(1).isValidFor(drone), "too heavy to lift");
    assertTrue(new DropPayloadStep().isValidFor(drone));
    assertTrue(new GoToStep(Vector3D.UP).isValidFor(drone));
    assertTrue(new HoverStep(1).isValidFor(drone));
    assertTrue(new LandStep().isValidFor(drone));
  }

  @Test
  public void exposesItsParameters() {
    assertEquals(15, new TakeOffStep(15).getAltitude(), 0);
    assertEquals(Vector3D.UP, new GoToStep(Vector3D.UP).getTarget());
    assertEquals(10, new HoverStep(10).getDuration(), 0);
  }

  @Test
  public void rejectsInvalidParameters() {
    assertThrows(IllegalArgumentException.class, () -> new TakeOffStep(0));
    assertThrows(IllegalArgumentException.class, () -> new TakeOffStep(Double.NaN));
    assertThrows(NullPointerException.class, () -> new GoToStep(null));
    assertThrows(IllegalArgumentException.class, () -> new GoToStep(new Vector3D(0, 0, -1)));
    assertThrows(IllegalArgumentException.class, () -> new HoverStep(-1));
  }

  @Test
  public void startRejectsIllegalLifecycleActions() {
    assertThrows(IllegalStateException.class, () -> new LandStep().start(quad()));
    assertThrows(IllegalStateException.class, () -> new DropPayloadStep().start(quad()));
    Drone crashed = quad();
    crashed.crash();
    assertThrows(IllegalStateException.class, () -> new TakeOffStep(1).start(crashed));
  }
}
