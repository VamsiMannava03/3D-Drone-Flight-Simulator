package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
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
import dronesimulation.model.physics.PhysicsConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link PickUpPayloadStep}: loading a parcel on the ground, refusing one too heavy to
 * fly with, and how the mission runner reports and follows either.
 */
public class PickUpPayloadStepTest {

  /** A quadcopter's heaviest load: 0.8 x 30 N / g - 1.5 kg. */
  private static final double QUAD_MOST = 0.8 * 30 / PhysicsConstants.GRAVITY - 1.5;

  private static Drone quad() {
    return new DroneBuilder(DroneType.QUADCOPTER, "q1").build();
  }

  @Test
  public void theHeaviestLoadLeavesAFifthOfTheThrustSpare() {
    assertEquals(QUAD_MOST, PickUpPayloadStep.heaviestFor(quad()), 1e-12);
    Drone heavy = new DroneBuilder(DroneType.QUADCOPTER, "h").mass(2.9).build();
    assertEquals(0, PickUpPayloadStep.heaviestFor(heavy), 0, "already too heavy for anything");
  }

  @Test
  public void liftsAParcelUpToTheLimitButNotAboveIt() {
    assertTrue(new PickUpPayloadStep(new Payload(QUAD_MOST)).canLift(quad()));
    assertFalse(new PickUpPayloadStep(new Payload(QUAD_MOST + 1e-9)).canLift(quad()));
  }

  @Test
  public void loadsTheParcelAsItStarts() {
    Drone drone = quad();
    PickUpPayloadStep step = new PickUpPayloadStep(new Payload(0.5));
    assertFalse(step.isComplete(drone));
    step.start(drone);
    assertTrue(step.isComplete(drone));
    assertEquals(Optional.of(new Payload(0.5)), drone.getPayload());
    assertEquals(2.0, drone.getMass(), 1e-12);
    assertEquals(Optional.empty(), step.getRefusal());
    step.execute(drone, 0.01);
    assertEquals(2.0, drone.getMass(), 1e-12, "loaded once");
  }

  @Test
  public void refusesATooHeavyParcelAndSaysWhy() {
    Drone drone = quad();
    PickUpPayloadStep step = new PickUpPayloadStep(new Payload(1.5));
    step.start(drone);
    assertTrue(step.isComplete(drone));
    assertTrue(drone.getPayload().isEmpty());
    assertEquals(Optional.of("1.50 kg is too heavy: loaded it would need 98 % of its thrust just"
        + " to hover; it can take at most 0.95 kg"), step.getRefusal());
  }

  @Test
  public void cannotLoadADroneInTheAir() {
    Drone drone = quad();
    drone.takeOff();
    assertThrows(IllegalStateException.class,
        () -> new PickUpPayloadStep(new Payload(0.5)).start(drone));
  }

  @Test
  public void suitsAnEmptyMultirotorOnly() {
    PickUpPayloadStep step = new PickUpPayloadStep(new Payload(0.5));
    assertTrue(step.isValidFor(quad()));
    Drone loaded = quad();
    loaded.attachPayload(new Payload(0.2));
    assertFalse(step.isValidFor(loaded));
    assertFalse(step.isValidFor(new DroneBuilder(DroneType.FIXED_WING, "p").build()));
    assertTrue(new PickUpPayloadStep(new Payload(9)).isValidFor(quad()),
        "too heavy is refused when it runs");
  }

  @Test
  public void standsStillWhileLoading() {
    assertSame(NullFlightController.INSTANCE,
        new PickUpPayloadStep(new Payload(0.5)).controller());
  }

  @Test
  public void aCopyIsFreshAndKeepsThePlanForARefusal() {
    List<MissionStep> home = List.of(new TakeOffStep(5), new LandStep());
    PickUpPayloadStep step = new PickUpPayloadStep(new Payload(3), home);
    step.start(quad());
    PickUpPayloadStep copy = (PickUpPayloadStep) step.copy();
    assertFalse(copy.isComplete(quad()));
    assertEquals(Optional.empty(), copy.getRefusal());
    assertEquals(new Payload(3), copy.getPayload());
    assertEquals(2, copy.getIfRefused().size());
    assertNotSame(home.get(0), copy.getIfRefused().get(0));
    assertEquals(List.of(), new PickUpPayloadStep(new Payload(1)).getIfRefused());
  }

  @Test
  public void needsAPayloadAndAPlan() {
    assertThrows(NullPointerException.class, () -> new PickUpPayloadStep(null));
    assertThrows(NullPointerException.class,
        () -> new PickUpPayloadStep(new Payload(1), null));
  }

  /** Runs a mission on a parked drone, recording what the runner and the drone report. */
  private static List<String> heard(Flight flight, double seconds) {
    EventBus bus = new EventBus();
    List<String> heard = new ArrayList<>();
    bus.subscribe(e -> heard.add(e.type() + (e.details().isEmpty() ? "" : " " + e.details())));
    flight.drone.setEvents(bus);
    flight.runner.setEvents(bus);
    flight.fly(seconds);
    bus.deliver();
    return heard;
  }

  @Test
  public void aLoadedParcelIsReportedAndFlown() {
    Flight flight = new Flight(new PickUpPayloadStep(new Payload(0.5)), new TakeOffStep(5),
        new DropPayloadStep(), new LandStep());
    List<String> heard = heard(flight, 60);
    assertEquals(List.of("PAYLOAD_PICKED_UP 0.5 kg", "MISSION_STEP_DONE PickUpPayloadStep",
        "TOOK_OFF", "MISSION_STEP_DONE TakeOffStep", "PAYLOAD_DROPPED 0.5 kg",
        "MISSION_STEP_DONE DropPayloadStep", "LANDED", "MISSION_STEP_DONE LandStep",
        "MISSION_COMPLETE"), heard);
  }

  @Test
  public void aRefusedParcelEndsAMissionWithNoPlanForIt() {
    Flight flight = new Flight(new PickUpPayloadStep(new Payload(2)), new TakeOffStep(5),
        new LandStep());
    List<String> heard = heard(flight, 10);
    assertTrue(flight.runner.isAborted());
    assertTrue(flight.runner.getFailure().orElseThrow()
        .startsWith("The drone refused the payload: 2.00 kg is too heavy"));
    assertEquals(1, heard.size(), heard.toString());
    assertTrue(heard.get(0).startsWith("PAYLOAD_REFUSED 2.00 kg is too heavy"), heard.get(0));
    assertTrue(flight.drone.getPayload().isEmpty());
    assertEquals(0, flight.drone.getPosition().z(), 1e-9, "it never left the ground");
  }

  @Test
  public void aRefusedParcelFliesThePlanForItInstead() {
    Vector3D elsewhere = new Vector3D(6, 2, 5);
    Flight flight = new Flight(
        new PickUpPayloadStep(new Payload(2), List.of(new TakeOffStep(5), new GoToStep(elsewhere),
            new LandStep())),
        new TakeOffStep(10), new HoverStep(30), new LandStep());
    List<String> heard = heard(flight, 120);
    assertTrue(flight.runner.isComplete());
    assertTrue(heard.get(0).startsWith("PAYLOAD_REFUSED"), heard.toString());
    assertFalse(heard.stream().anyMatch(e -> e.startsWith("PAYLOAD_PICKED_UP")));
    assertTrue(flight.drone.isLanded());
    assertEquals(6, flight.drone.getPosition().x(), 0.5, "it flew the plan for a refusal");
    assertEquals(2, flight.drone.getPosition().y(), 0.5);
  }
}
