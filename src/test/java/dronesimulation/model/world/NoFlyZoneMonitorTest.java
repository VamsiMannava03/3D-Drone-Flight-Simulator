package dronesimulation.model.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.NullDrone;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.NullEventPublisher;
import dronesimulation.model.events.SimulationEventType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NoFlyZoneMonitor}.
 */
class NoFlyZoneMonitorTest {

  private static final Vector3D OUTSIDE = new Vector3D(200, 0, 30);
  private static final Vector3D IN_HOSPITAL = new Vector3D(10, 0, 30);
  // Inside both the hospital and the school
  private static final Vector3D IN_BOTH = new Vector3D(45, 0, 30);
  // Slow enough to land, in m/s
  private static final double SOFT_TOUCHDOWN = 0.5;

  /** Writes each published event to a log as "droneId TYPE details". */
  private static class RecordingPublisher implements EventPublisher {

    private final List<String> log = new ArrayList<>();

    @Override
    public void publish(SimulationEventType type, String droneId, String details) {
      log.add(droneId + " " + type + " " + details);
    }
  }

  private final NoFlyZone hospital = new NoFlyZone("hospital", 0, 0, 50, 120);
  private final NoFlyZone school = new NoFlyZone("school", 80, 0, 40, 60);
  private RecordingPublisher events;
  private NoFlyZoneMonitor monitor;

  @BeforeEach
  void setUp() {
    events = new RecordingPublisher();
    monitor = new NoFlyZoneMonitor(List.of(hospital, school), events);
  }

  private static Drone parkedAt(String id, Vector3D position) {
    return new DroneBuilder(DroneType.QUADCOPTER, id).position(position).build();
  }

  private static Drone flyingAt(String id, Vector3D position) {
    Drone drone = parkedAt(id, position);
    drone.takeOff();
    return drone;
  }

  @Test
  void reportsNothingOutsideEveryZone() {
    Drone q1 = flyingAt("q1", OUTSIDE);

    monitor.check(List.of(q1));

    assertTrue(events.log.isEmpty());
    assertTrue(monitor.getZonesOf("q1").isEmpty());
  }

  @Test
  void reportsEnteringOnce() {
    Drone q1 = flyingAt("q1", OUTSIDE);
    monitor.check(List.of(q1));

    q1.setPosition(IN_HOSPITAL);
    monitor.check(List.of(q1));
    monitor.check(List.of(q1));

    assertEquals(List.of("q1 ZONE_ENTERED hospital"), events.log);
    assertEquals(List.of("hospital"), monitor.getZonesOf("q1"));
  }

  @Test
  void reportsLeaving() {
    Drone q1 = flyingAt("q1", IN_HOSPITAL);
    monitor.check(List.of(q1));

    q1.setPosition(OUTSIDE);
    monitor.check(List.of(q1));

    assertEquals(List.of("q1 ZONE_ENTERED hospital", "q1 ZONE_EXITED hospital"), events.log);
    assertTrue(monitor.getZonesOf("q1").isEmpty());
  }

  @Test
  void reportsEnteringAgainAfterLeaving() {
    Drone q1 = flyingAt("q1", IN_HOSPITAL);
    monitor.check(List.of(q1));
    q1.setPosition(OUTSIDE);
    monitor.check(List.of(q1));

    q1.setPosition(IN_HOSPITAL);
    monitor.check(List.of(q1));

    assertEquals(3, events.log.size());
    assertEquals("q1 ZONE_ENTERED hospital", events.log.get(2));
  }

  @Test
  void reportsEachOverlappingZoneInOrder() {
    Drone q1 = flyingAt("q1", IN_BOTH);

    monitor.check(List.of(q1));

    assertEquals(List.of("q1 ZONE_ENTERED hospital", "q1 ZONE_ENTERED school"), events.log);
    assertEquals(List.of("hospital", "school"), monitor.getZonesOf("q1"));
  }

  @Test
  void movingFromOneZoneToAnotherReportsBoth() {
    Drone q1 = flyingAt("q1", IN_HOSPITAL);
    monitor.check(List.of(q1));

    q1.setPosition(new Vector3D(100, 0, 30));
    monitor.check(List.of(q1));

    assertEquals(List.of(
        "q1 ZONE_ENTERED hospital",
        "q1 ZONE_EXITED hospital",
        "q1 ZONE_ENTERED school"), events.log);
  }

  @Test
  void tracksEachDroneSeparatelyInListOrder() {
    Drone q1 = flyingAt("q1", IN_HOSPITAL);
    Drone q2 = flyingAt("q2", OUTSIDE);
    Drone q3 = flyingAt("q3", IN_HOSPITAL);

    monitor.check(List.of(q3, q2, q1));

    assertEquals(List.of("q3 ZONE_ENTERED hospital", "q1 ZONE_ENTERED hospital"), events.log);
  }

  @Test
  void aParkedDroneInsideAZoneIsNotInIt() {
    Drone parked = parkedAt("p1", IN_HOSPITAL);

    monitor.check(List.of(parked));

    assertTrue(events.log.isEmpty());
    assertTrue(monitor.getZonesOf("p1").isEmpty());
  }

  @Test
  void takingOffInsideAZoneReportsEntering() {
    Drone p1 = parkedAt("p1", IN_HOSPITAL);
    monitor.check(List.of(p1));

    p1.takeOff();
    monitor.check(List.of(p1));

    assertEquals(List.of("p1 ZONE_ENTERED hospital"), events.log);
  }

  @Test
  void landingInsideAZoneReportsLeavingOnceItIsDown() {
    Drone q1 = flyingAt("q1", IN_HOSPITAL);
    monitor.check(List.of(q1));

    // Still in the air while landing
    q1.land();
    monitor.check(List.of(q1));
    assertEquals(List.of("hospital"), monitor.getZonesOf("q1"));

    q1.onGroundContact(SOFT_TOUCHDOWN);
    monitor.check(List.of(q1));

    assertEquals(List.of("q1 ZONE_ENTERED hospital", "q1 ZONE_EXITED hospital"), events.log);
    assertTrue(monitor.getZonesOf("q1").isEmpty());
  }

  @Test
  void crashingInsideAZoneReportsLeaving() {
    Drone q1 = flyingAt("q1", IN_BOTH);
    monitor.check(List.of(q1));

    q1.crash();
    monitor.check(List.of(q1));
    monitor.check(List.of(q1));

    assertEquals(List.of(
        "q1 ZONE_ENTERED hospital",
        "q1 ZONE_ENTERED school",
        "q1 ZONE_EXITED hospital",
        "q1 ZONE_EXITED school"), events.log);
    assertTrue(monitor.getZonesOf("q1").isEmpty());
  }

  @Test
  void aDroneRemovedFromTheListLeavesItsZones() {
    Drone q1 = flyingAt("q1", IN_HOSPITAL);
    monitor.check(List.of(q1));

    monitor.check(List.of());
    monitor.check(List.of());
    monitor.check(List.of(q1));

    // Entries and exits always pair up
    assertEquals(List.of(
        "q1 ZONE_ENTERED hospital",
        "q1 ZONE_EXITED hospital",
        "q1 ZONE_ENTERED hospital"), events.log);
  }

  @Test
  void removedDronesLeaveAfterTheListedOnesInTheirOldOrder() {
    Drone q2 = flyingAt("q2", IN_HOSPITAL);
    Drone q1 = flyingAt("q1", IN_HOSPITAL);
    Drone q3 = flyingAt("q3", OUTSIDE);
    monitor.check(List.of(q2, q1, q3));
    events.log.clear();

    q3.setPosition(IN_HOSPITAL);
    monitor.check(List.of(q3));

    assertEquals(List.of(
        "q3 ZONE_ENTERED hospital",
        "q2 ZONE_EXITED hospital",
        "q1 ZONE_EXITED hospital"), events.log);
  }

  @Test
  void aNullDroneIsIgnored() {
    // The null drone sits at the origin, the hospital's centre
    Drone q1 = flyingAt("q1", OUTSIDE);

    monitor.check(List.of(NullDrone.INSTANCE, q1, NullDrone.INSTANCE));

    assertTrue(events.log.isEmpty());
    assertTrue(monitor.getZonesOf(NullDrone.INSTANCE.getId()).isEmpty());
  }

  @Test
  void aRealDroneNamedLikeTheNullDroneIsTracked() {
    Drone named = flyingAt(NullDrone.INSTANCE.getId(), IN_HOSPITAL);

    monitor.check(List.of(NullDrone.INSTANCE, named));

    assertEquals(List.of(named.getId() + " ZONE_ENTERED hospital"), events.log);
  }

  @Test
  void zonesOfADroneCannotBeChanged() {
    monitor.check(List.of(flyingAt("q1", IN_HOSPITAL)));

    assertThrows(UnsupportedOperationException.class,
        () -> monitor.getZonesOf("q1").add("school"));
  }

  @Test
  void withNoZonesReportsNothing() {
    NoFlyZoneMonitor empty = new NoFlyZoneMonitor(List.of(), events);

    empty.check(List.of(flyingAt("q1", IN_HOSPITAL)));

    assertTrue(events.log.isEmpty());
    assertTrue(empty.getZones().isEmpty());
  }

  @Test
  void worksWithTheNullPublisher() {
    NoFlyZoneMonitor quiet = new NoFlyZoneMonitor(List.of(hospital), NullEventPublisher.INSTANCE);

    quiet.check(List.of(flyingAt("q1", IN_HOSPITAL)));

    assertEquals(List.of("hospital"), quiet.getZonesOf("q1"));
  }

  @Test
  void keepsItsOwnCopyOfTheZones() {
    List<NoFlyZone> zones = new ArrayList<>();
    zones.add(hospital);
    NoFlyZoneMonitor own = new NoFlyZoneMonitor(zones, events);

    zones.add(school);

    assertEquals(List.of(hospital), own.getZones());
    assertThrows(UnsupportedOperationException.class, () -> own.getZones().add(school));
  }

  @Test
  void zonesOfAnUnknownDroneIsEmpty() {
    assertTrue(monitor.getZonesOf("nobody").isEmpty());
  }

  @Test
  void rejectsBadZones() {
    List<NoFlyZone> withNull = new ArrayList<>();
    withNull.add(null);
    NoFlyZone sameId = new NoFlyZone("hospital", 500, 500, 10, 10);

    assertThrows(NullPointerException.class, () -> new NoFlyZoneMonitor(null, events));
    assertThrows(NullPointerException.class, () -> new NoFlyZoneMonitor(List.of(), null));
    assertThrows(NullPointerException.class, () -> new NoFlyZoneMonitor(withNull, events));
    assertThrows(IllegalArgumentException.class,
        () -> new NoFlyZoneMonitor(List.of(hospital, sameId), events));
  }

  @Test
  void rejectsBadDrones() {
    List<Drone> withNull = new ArrayList<>();
    withNull.add(null);
    Drone q1 = flyingAt("q1", OUTSIDE);
    Drone alsoQ1 = flyingAt("q1", IN_HOSPITAL);

    assertThrows(NullPointerException.class, () -> monitor.check(null));
    assertThrows(NullPointerException.class, () -> monitor.check(withNull));
    assertThrows(IllegalArgumentException.class, () -> monitor.check(List.of(q1, alsoQ1)));
    assertThrows(NullPointerException.class, () -> monitor.getZonesOf(null));
    assertTrue(events.log.isEmpty());
  }
}
