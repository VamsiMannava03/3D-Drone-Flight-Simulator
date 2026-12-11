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
import dronesimulation.model.events.EventBus;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import dronesimulation.model.drones.ExactWeight;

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
  public void twoDronesCanFlyOnePlanAtOnce() {
    MissionStep[] shared = MissionFile.parse("takeoff 10\nhover 5\nland").steps()
        .toArray(MissionStep[]::new);
    double aloneTime = new Flight(shared).fly(60);
    Drone b = new DroneBuilder(DroneType.QUADCOPTER, "b").position(new Vector3D(20, 0, 0))
        .build();
    Flight first = new Flight(shared);
    Flight second = new Flight(b, shared);
    int ticks = 0;
    while (!first.runner.isComplete() && ticks < 6000) {
      first.tick();
      second.tick();
      ticks++;
    }
    assertTrue(second.runner.isComplete());
    assertEquals(1, first.drone.getPosition().x(), 0.1);
    assertEquals(20, b.getPosition().x(), 0.1);
    assertEquals(aloneTime, ticks * Flight.DT, 2 * Flight.DT);
  }

  @Test
  public void anOverweightTakeOffAbortsTheMission() {
    Drone heavy = quad();
    heavy.attachPayload(new Payload(2));
    Flight flight = new Flight(heavy, new TakeOffStep(5), new LandStep());
    flight.fly(5);
    assertTrue(flight.runner.isAborted());
    assertTrue(flight.runner.getFailure().orElseThrow().startsWith("TakeOffStep could not start"));
  }

  @Test
  public void anAbortedDroneHoldsItsAltitude() {
    Flight flight = new Flight(new TakeOffStep(15), new HoverStep(60));
    flight.fly(20);
    flight.runner.abort();
    Vector3D stopped = flight.drone.getPosition();
    for (int i = 0; i < 500; i++) {
      flight.tick();
    }
    assertTrue(flight.drone.getPosition().subtract(stopped).magnitude() < 0.1,
        "drifted to " + flight.drone.getPosition());
  }

  @Test
  public void anAbortMidClimbEndsTheTakeOff() {
    Flight flight = new Flight(new TakeOffStep(15), new HoverStep(60));
    flight.fly(2);
    assertTrue(flight.drone.isTakingOff());
    flight.runner.abort();
    assertFalse(flight.drone.isTakingOff());
    assertTrue(flight.drone.isActive());
  }

  @Test
  public void aDroneDivertedMidClimbLandsSoftly() {
    Flight flight = new Flight(new TakeOffStep(15), new HoverStep(60));
    flight.fly(2);
    assertTrue(flight.drone.getPosition().z() > 1);
    flight.runner.divert(new MissionPlan(List.of(new GoToStep(new Vector3D(1, 2, 0)))));
    for (int i = 0; i < 3000 && !flight.drone.isLanded(); i++) {
      flight.tick();
    }
    assertTrue(flight.drone.isLanded(), "ended " + flight.drone.getState().name());
  }

  @Test
  public void reportsTheMissionAndTheDronesEventsInOrder() {
    Drone drone = quad();
    drone.attachPayload(new Payload(0.5));
    Flight flight = new Flight(drone, new TakeOffStep(5), new DropPayloadStep(), new LandStep());
    EventBus bus = new EventBus();
    List<String> heard = new ArrayList<>();
    bus.subscribe(e -> heard.add(e.type() + (e.details().isEmpty() ? "" : " " + e.details())));
    drone.setEvents(bus);
    flight.runner.setEvents(bus);

    flight.fly(60);
    bus.deliver();

    assertEquals(List.of("TOOK_OFF", "MISSION_STEP_DONE TakeOffStep", "PAYLOAD_DROPPED 0.5 kg",
        "MISSION_STEP_DONE DropPayloadStep", "LANDED", "MISSION_STEP_DONE LandStep",
        "MISSION_COMPLETE"), heard);
  }

  @Test
  public void anAbortedMissionIsNotReportedComplete() {
    Flight flight = new Flight(new TakeOffStep(5), new HoverStep(60));
    EventBus bus = new EventBus();
    List<String> heard = new ArrayList<>();
    bus.subscribe(e -> heard.add(e.type().name()));
    flight.runner.setEvents(bus);

    flight.fly(1);
    flight.runner.abort();
    for (int i = 0; i < 1000; i++) {
      flight.tick();
    }
    bus.deliver();

    assertEquals(List.of(), heard);
    assertThrows(NullPointerException.class, () -> flight.runner.setEvents(null));
  }

  @Test
  public void aCrashEndsTheMission() {
    Drone weak = new DroneBuilder(DroneType.QUADCOPTER, "w").battery(0.5, 300).build();
    Flight flight = new Flight(weak, new TakeOffStep(10), new HoverStep(30), new LandStep());
    flight.fly(120);
    assertTrue(weak.isCrashed());
    assertTrue(flight.runner.isAborted());
    assertEquals("The drone crashed", flight.runner.getFailure().orElseThrow());
  }

  @Test
  public void copiesHaveTheSameSettingsAndNoProgress() {
    assertEquals(15, ((TakeOffStep) new TakeOffStep(15).copy()).getAltitude(), 0);
    assertEquals(Vector3D.UP, ((GoToStep) new GoToStep(Vector3D.UP).copy()).getTarget());
    assertEquals(3, ((HoverStep) new HoverStep(3).copy()).getDuration(), 0);
    DropPayloadStep drop = new DropPayloadStep();
    Drone drone = quad();
    drone.attachPayload(new Payload(1));
    drop.start(drone);
    assertFalse(drop.copy().isComplete(drone));
    assertSame(NullMissionStep.INSTANCE, NullMissionStep.INSTANCE.copy());
    assertInstanceOfLand(new LandStep().copy());
  }

  private static void assertInstanceOfLand(MissionStep step) {
    assertTrue(step instanceof LandStep);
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
    assertThrows(IllegalArgumentException.class, () -> new TakeOffStep(0.9));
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

  @Test
  public void aTakeOffIsNotValidForADroneThatWeighsExactlyItsThrust() {
    assertFalse(new TakeOffStep(5).isValidFor(ExactWeight.quadAsHeavyAsItsThrust()));
  }

  @Test
  public void aHoverOfNoTimeIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> new HoverStep(0));
  }

  @Test
  public void aHoverIsNotDoneOneStepBeforeItsTime() {
    Drone drone = new DroneBuilder(DroneType.QUADCOPTER, "q1").build();
    HoverStep hover = new HoverStep(0.05);
    hover.start(drone);
    for (int i = 0; i < 4; i++) {
      hover.execute(drone, 0.01);
    }
    assertFalse(hover.isComplete(drone));
  }

  @Test
  public void aHoverIsDoneOnTheStepItsTimeIsUp() {
    Drone drone = new DroneBuilder(DroneType.QUADCOPTER, "q1").build();
    HoverStep hover = new HoverStep(0.05);
    hover.start(drone);
    for (int i = 0; i < 5; i++) {
      hover.execute(drone, 0.01);
    }
    assertTrue(hover.isComplete(drone));
  }
}
