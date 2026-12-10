package dronesimulation.model.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import dronesimulation.model.obstacles.BoxObstacle;
import dronesimulation.model.obstacles.ObstacleField;
import dronesimulation.model.obstacles.SphereObstacle;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link CollisionDetector}.
 */
class CollisionDetectorTest {

  private static final double RADIUS = 0.5;

  /** Writes each published event to a log as "droneId TYPE details". */
  private static class RecordingPublisher implements EventPublisher {

    private final List<String> log = new ArrayList<>();

    @Override
    public void publish(SimulationEventType type, String droneId, String details) {
      log.add(droneId + " " + type + " " + details);
    }
  }

  private ObstacleField obstacles;
  private RecordingPublisher events;
  private CollisionDetector detector;

  @BeforeEach
  void setUp() {
    obstacles = new ObstacleField();
    // A 10 m cube with one corner at the origin
    obstacles.add(new BoxObstacle("b3", new Vector3D(0, 0, 0), new Vector3D(10, 10, 10)));
    events = new RecordingPublisher();
    detector = new CollisionDetector(obstacles, events);
  }

  private static Drone parked(String id, Vector3D position) {
    return new DroneBuilder(DroneType.QUADCOPTER, id).radius(RADIUS).position(position).build();
  }

  private static Drone flying(String id, Vector3D position) {
    Drone drone = parked(id, position);
    drone.takeOff();
    return drone;
  }

  @Test
  void findsNothingWhenEveryoneIsClear() {
    Drone q1 = flying("q1", new Vector3D(20, 0, 5));
    Drone q2 = flying("q2", new Vector3D(30, 0, 5));

    List<String> crashed = detector.check(List.of(q1, q2));

    assertTrue(crashed.isEmpty());
    assertTrue(events.log.isEmpty());
    assertFalse(q1.isCrashed());
    assertFalse(q2.isCrashed());
  }

  @Test
  void acceptsAnEmptyList() {
    assertTrue(detector.check(List.of()).isEmpty());
  }

  @Test
  void aFlyingDroneInsideAnObstacleCrashes() {
    Drone q1 = flying("q1", new Vector3D(5, 5, 5));

    List<String> crashed = detector.check(List.of(q1));

    assertEquals(List.of("q1"), crashed);
    assertEquals(List.of("q1 COLLISION hit obstacle b3"), events.log);
    assertTrue(q1.isCrashed());
  }

  @Test
  void touchingTheSurfaceCounts() {
    // Exactly one radius from the face at x = 10
    Drone q1 = flying("q1", new Vector3D(10 + RADIUS, 5, 5));

    assertEquals(List.of("q1"), detector.check(List.of(q1)));
  }

  @Test
  void justClearOfTheSurfaceIsSafe() {
    Drone q1 = flying("q1", new Vector3D(10 + RADIUS + 0.01, 5, 5));

    assertTrue(detector.check(List.of(q1)).isEmpty());
  }

  @Test
  void worksWithSphereObstacles() {
    obstacles.add(new SphereObstacle("tree", new Vector3D(50, 0, 0), 2));
    Drone q1 = flying("q1", new Vector3D(50, 0, 2.4));

    detector.check(List.of(q1));

    assertEquals(List.of("q1 COLLISION hit obstacle tree"), events.log);
  }

  @Test
  void aDroneTouchingTwoObstaclesGetsOneEventForEach() {
    // A second box sharing the face at x = 10
    obstacles.add(new BoxObstacle("b4", new Vector3D(10, 0, 0), new Vector3D(20, 10, 10)));
    Drone q1 = flying("q1", new Vector3D(10, 5, 5));

    List<String> crashed = detector.check(List.of(q1));

    assertEquals(List.of("q1"), crashed);
    assertEquals(List.of("q1 COLLISION hit obstacle b3", "q1 COLLISION hit obstacle b4"),
        events.log);
  }

  @Test
  void aDroneTakingOffFromARooftopCrashes() {
    // Parked on top of b3, touching the roof at z = 10
    Drone q1 = parked("q1", new Vector3D(5, 5, 10 + RADIUS));
    assertTrue(detector.check(List.of(q1)).isEmpty());

    q1.takeOff();

    assertEquals(List.of("q1"), detector.check(List.of(q1)));
  }

  @Test
  void aParkedDroneInsideAnObstacleIsIgnored() {
    Drone q1 = parked("q1", new Vector3D(5, 5, 5));

    assertTrue(detector.check(List.of(q1)).isEmpty());
    assertFalse(q1.isCrashed());
  }

  @Test
  void twoFlyingDronesThatTouchBothCrash() {
    Drone q1 = flying("q1", new Vector3D(20, 0, 5));
    Drone q2 = flying("q2", new Vector3D(20.9, 0, 5));

    List<String> crashed = detector.check(List.of(q1, q2));

    assertEquals(List.of("q1", "q2"), crashed);
    assertEquals(List.of("q1 COLLISION hit drone q2", "q2 COLLISION hit drone q1"), events.log);
    assertTrue(q1.isCrashed());
    assertTrue(q2.isCrashed());
  }

  @Test
  void dronesExactlyTwoRadiiApartTouch() {
    Drone q1 = flying("q1", new Vector3D(20, 0, 5));
    Drone q2 = flying("q2", new Vector3D(20 + 2 * RADIUS, 0, 5));

    assertEquals(List.of("q1", "q2"), detector.check(List.of(q1, q2)));
  }

  @Test
  void aDroneFlyingIntoAParkedOneCrashesBoth() {
    Drone parkedDrone = parked("p1", new Vector3D(20, 0, 0));
    Drone flyingDrone = flying("q1", new Vector3D(20, 0, 0.5));

    List<String> crashed = detector.check(List.of(parkedDrone, flyingDrone));

    assertEquals(List.of("p1", "q1"), crashed);
    assertTrue(parkedDrone.isCrashed());
  }

  @Test
  void twoParkedDronesNeverCollide() {
    Drone p1 = parked("p1", new Vector3D(20, 0, 0));
    Drone p2 = parked("p2", new Vector3D(20.5, 0, 0));

    assertTrue(detector.check(List.of(p1, p2)).isEmpty());
  }

  @Test
  void takingOffNextToATouchingParkedDroneCrashesBoth() {
    // Further apart than either radius but closer than the two added
    Drone p1 = parked("p1", new Vector3D(20, 0, 0));
    Drone p2 = parked("p2", new Vector3D(20.9, 0, 0));
    p1.takeOff();

    assertEquals(List.of("p1", "p2"), detector.check(List.of(p1, p2)));
    assertTrue(p1.isCrashed());
    assertTrue(p2.isCrashed());
  }

  @Test
  void aNullDroneIsIgnored() {
    // No obstacles, so only the null drone at the origin is close enough to hit
    CollisionDetector open = new CollisionDetector(new ObstacleField(), events);
    Drone q1 = flying("q1", new Vector3D(0.3, 0, 0.2));
    Drone none = NullDrone.INSTANCE;

    assertTrue(open.check(List.of(none, q1)).isEmpty());
    assertTrue(open.check(List.of(q1, none, NullDrone.INSTANCE)).isEmpty());
    assertFalse(q1.isCrashed());
    assertTrue(events.log.isEmpty());
  }

  @Test
  void aRealDroneNamedLikeTheNullDroneIsAccepted() {
    Drone named = flying(NullDrone.INSTANCE.getId(), new Vector3D(20, 0, 5));

    assertTrue(detector.check(List.of(NullDrone.INSTANCE, named)).isEmpty());
  }

  @Test
  void aWreckIsIgnored() {
    Drone wreck = flying("w1", new Vector3D(20, 0, 5));
    wreck.crash();
    Drone q1 = flying("q1", new Vector3D(20.5, 0, 5));

    assertTrue(detector.check(List.of(wreck, q1)).isEmpty());
    assertTrue(detector.check(List.of(q1, wreck)).isEmpty());
    assertFalse(q1.isCrashed());
  }

  @Test
  void aDroneThatHitsTwoThingsGetsTwoEventsAndCrashesOnce() {
    // q1 is just inside the box and touching q2 outside it
    Drone q1 = flying("q1", new Vector3D(10.2, 5, 5));
    Drone q2 = flying("q2", new Vector3D(11, 5, 5));

    List<String> crashed = detector.check(List.of(q1, q2));

    assertEquals(List.of("q1", "q2"), crashed);
    assertEquals(List.of(
        "q1 COLLISION hit obstacle b3",
        "q1 COLLISION hit drone q2",
        "q2 COLLISION hit drone q1"), events.log);
  }

  @Test
  void findsEveryCollisionBeforeCrashingAnyone() {
    // q1 touches q2 and q2 touches q3, but q1 and q3 are apart
    Drone q1 = flying("q1", new Vector3D(20, 0, 5));
    Drone q2 = flying("q2", new Vector3D(20.9, 0, 5));
    Drone q3 = flying("q3", new Vector3D(21.8, 0, 5));

    List<String> crashed = detector.check(List.of(q1, q2, q3));

    assertEquals(List.of("q1", "q2", "q3"), crashed);
    assertEquals(4, events.log.size());
  }

  @Test
  void theOrderOfTheDronesDoesNotChangeWhoCrashes() {
    Drone q1 = flying("q1", new Vector3D(20, 0, 5));
    Drone q2 = flying("q2", new Vector3D(20.9, 0, 5));
    Drone q3 = flying("q3", new Vector3D(40, 0, 5));

    List<String> crashed = detector.check(List.of(q3, q2, q1));

    assertEquals(List.of("q2", "q1"), crashed);
    assertFalse(q3.isCrashed());
  }

  @Test
  void aCrashedDroneIsNotReportedAgainNextStep() {
    Drone q1 = flying("q1", new Vector3D(5, 5, 5));
    detector.check(List.of(q1));

    List<String> crashed = detector.check(List.of(q1));

    assertTrue(crashed.isEmpty());
    assertEquals(1, events.log.size());
  }

  @Test
  void worksWithTheNullPublisher() {
    CollisionDetector quiet = new CollisionDetector(obstacles, NullEventPublisher.INSTANCE);
    Drone q1 = flying("q1", new Vector3D(5, 5, 5));

    assertEquals(List.of("q1"), quiet.check(List.of(q1)));
  }

  @Test
  void rejectsBadInput() {
    Drone q1 = flying("q1", new Vector3D(20, 0, 5));
    List<Drone> withNull = new ArrayList<>();
    withNull.add(null);

    assertThrows(NullPointerException.class, () -> new CollisionDetector(null, events));
    assertThrows(NullPointerException.class, () -> new CollisionDetector(obstacles, null));
    assertThrows(NullPointerException.class, () -> detector.check(null));
    assertThrows(NullPointerException.class, () -> detector.check(withNull));
    assertThrows(IllegalArgumentException.class, () -> detector.check(List.of(q1, q1)));
  }

  @Test
  void rejectsTwoDronesWithTheSameId() {
    Drone first = flying("q1", new Vector3D(20, 0, 5));
    Drone second = flying("q1", new Vector3D(40, 0, 5));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> detector.check(List.of(first, second)));
    assertEquals("Drone id listed twice: q1", e.getMessage());
    assertFalse(first.isCrashed());
  }
}
