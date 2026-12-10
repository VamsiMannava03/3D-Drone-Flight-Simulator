package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.events.EventBus;
import dronesimulation.model.events.SimulationEvent;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the events that {@link AbstractDrone} reports.
 */
public class DroneEventsTest {

  private final EventBus bus = new EventBus();
  private final List<String> heard = new ArrayList<>();
  private final Quadcopter drone =
      (Quadcopter) new DroneBuilder(DroneType.QUADCOPTER, "q1").battery(1, 300).build();

  @BeforeEach
  void connect() {
    bus.subscribe(e -> heard.add(describe(e)));
    drone.setEvents(bus);
  }

  private static String describe(SimulationEvent event) {
    return event.details().isEmpty() ? event.type().name() : event.type() + " " + event.details();
  }

  private List<String> delivered() {
    bus.deliver();
    return heard;
  }

  @Test
  public void reportsTakeOffAndLanding() {
    drone.takeOff();
    drone.climbComplete();
    drone.onGroundContact(1);
    assertEquals(List.of("TOOK_OFF", "LANDED"), delivered());
  }

  @Test
  public void reportsAHardTouchdownAsACrash() {
    drone.takeOff();
    drone.onGroundContact(16.7);
    assertEquals(List.of("TOOK_OFF", "CRASHED hit the ground at 16.7 m/s"), delivered());
  }

  @Test
  public void reportsACrashOnlyOnce() {
    drone.takeOff();
    drone.crash();
    assertThrows(IllegalStateException.class, drone::crash);
    drone.onGroundContact(16.7);
    assertEquals(List.of("TOOK_OFF", "CRASHED"), delivered());
  }

  @Test
  public void reportsLowBatteryOnceThenAnEmptyBatteryOnce() {
    drone.takeOff();
    drone.setThrottle(1);
    // 1 Wh at 300 W lasts 12 s; run past that
    for (int i = 0; i < 1500; i++) {
      drone.update(0.01);
    }
    assertEquals(List.of("TOOK_OFF", "LOW_BATTERY 19.9%", "BATTERY_DEPLETED"), delivered());
  }

  @Test
  public void reportsBothBatteryEventsWhenOneStepEmptiesIt() {
    drone.takeOff();
    drone.setThrottle(1);
    drone.update(20);
    assertEquals(List.of("TOOK_OFF", "LOW_BATTERY 0.0%", "BATTERY_DEPLETED"), delivered());
  }

  @Test
  public void reportsLowBatteryAgainWhenTakingOffLow() {
    drone.takeOff();
    drone.setThrottle(1);
    // 1 Wh at 300 W: 10.2 s at full throttle leaves 15%
    for (int i = 0; i < 1020; i++) {
      drone.update(0.01);
    }
    drone.climbComplete();
    drone.onGroundContact(1);
    drone.takeOff();
    assertEquals(List.of("TOOK_OFF", "LOW_BATTERY 19.9%", "LANDED", "TOOK_OFF",
        "LOW_BATTERY 15.0%"), delivered());
  }

  @Test
  public void aFullBatteryIsNotReportedLowOnTakeOff() {
    drone.takeOff();
    assertEquals(List.of("TOOK_OFF"), delivered());
  }

  @Test
  public void aRefusedTakeOffReportsNothing() {
    drone.attachPayload(new Payload(5));
    assertThrows(IllegalStateException.class, drone::takeOff);
    drone.releasePayload();
    drone.takeOff();
    assertEquals(List.of("PAYLOAD_DROPPED 5.0 kg", "TOOK_OFF"), delivered());
    heard.clear();
    assertThrows(IllegalStateException.class, drone::takeOff);
    assertEquals(List.of(), delivered());
  }

  @Test
  public void aRefusedTakeOffWithALowBatteryReportsNothing() {
    drone.takeOff();
    drone.setThrottle(1);
    drone.update(10.2);
    drone.climbComplete();
    assertThrows(IllegalStateException.class, drone::takeOff);
    drone.onGroundContact(1);
    drone.attachPayload(new Payload(5));
    assertThrows(IllegalStateException.class, drone::takeOff);
    assertEquals(List.of("TOOK_OFF", "LOW_BATTERY 15.0%", "LANDED"), delivered());
  }

  @Test
  public void aPlaneLaunchedLowReportsItToo() {
    FixedWing plane =
        (FixedWing) new DroneBuilder(DroneType.FIXED_WING, "p1").battery(1, 200).build();
    plane.setEvents(bus);
    plane.takeOff();
    plane.setThrottle(1);
    plane.update(15.3); // 1 Wh at 200 W: 15.3 s at full throttle leaves 15%
    plane.climbComplete();
    plane.onGroundContact(1);

    plane.takeOff();

    assertEquals(List.of("TOOK_OFF", "LOW_BATTERY 15.0%", "LANDED", "TOOK_OFF",
        "LOW_BATTERY 15.0%"), delivered(), "the catapult launch reports it like a lift-off");
  }

  @Test
  public void exactlyTheLowLevelIsNotLowUntilItDropsBelow() {
    drone.takeOff();
    drone.setThrottle(1);
    // 1 Wh at 300 W: 9.6 s at full throttle leaves exactly 20%
    drone.update(9.6);
    assertEquals(AbstractDrone.LOW_BATTERY_LEVEL, drone.getBatteryLevel(), 0);
    drone.climbComplete();
    drone.onGroundContact(1);
    drone.takeOff();
    drone.setThrottle(1); // landing turns the throttle off (#49)
    drone.update(0.01);
    drone.update(0.01);
    assertEquals(List.of("TOOK_OFF", "LANDED", "TOOK_OFF", "LOW_BATTERY 19.9%"), delivered());
  }

  @Test
  public void rejectsAnIdWithALineBreak() {
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "q\n1").build());
    assertThrows(IllegalArgumentException.class,
        () -> new DroneBuilder(DroneType.QUADCOPTER, "q\r1").build());
  }

  @Test
  public void reportsAPayloadDrop() {
    drone.attachPayload(new Payload(0.5));
    drone.releasePayload();
    assertEquals(List.of("PAYLOAD_DROPPED 0.5 kg"), delivered());
  }

  @Test
  public void stampsEventsWithTheBusTime() {
    bus.setTime(4.2);
    drone.takeOff();
    List<SimulationEvent> events = new ArrayList<>();
    bus.subscribe(events::add);
    bus.deliver();
    assertEquals(4.2, events.get(0).time(), 0);
    assertEquals("q1", events.get(0).droneId());
  }

  @Test
  public void rejectsANullPublisher() {
    assertThrows(NullPointerException.class, () -> drone.setEvents(null));
  }
}
