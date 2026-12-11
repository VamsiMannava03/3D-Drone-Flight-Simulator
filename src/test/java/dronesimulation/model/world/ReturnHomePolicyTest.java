package dronesimulation.model.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
import dronesimulation.model.control.ReturnToHomeController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.events.EventBus;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.SimulationEvent;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.HoverStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionRunner;
import dronesimulation.model.missions.MissionStep;
import dronesimulation.model.missions.TakeOffStep;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.PhysicsEngine;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ReturnHomePolicy}.
 */
class ReturnHomePolicyTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  // Not at the origin, so swapping x and y shows up
  private static final Vector3D HOME = new Vector3D(2, 3, 0);
  private static final double SAFE_HEIGHT = 20;
  // How far below its start height a returning drone may sag in gusts or while braking
  private static final double ALLOWED_DIP = 0.5;
  private static final int THREE_SECONDS = 300;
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

  private RecordingPublisher events;
  private ReturnHomePolicy policy;

  @BeforeEach
  void setUp() {
    events = new RecordingPublisher();
    policy = new ReturnHomePolicy(events, SAFE_HEIGHT);
  }

  private static Drone drone(String id, Vector3D position) {
    return new DroneBuilder(DroneType.QUADCOPTER, id).position(position).build();
  }

  private static Drone flying(String id, Vector3D position) {
    Drone drone = drone(id, position);
    drone.takeOff();
    drone.climbComplete();
    return drone;
  }

  private static MissionRunner longHover(Drone drone) {
    return new MissionRunner(new MissionPlan(List.of(new HoverStep(1000))), drone);
  }

  private static SimulationEvent lowBattery(String id) {
    return new SimulationEvent(SimulationEventType.LOW_BATTERY, 5, id, "19.9%");
  }

  private static ReturnToHomeController returnOf(MissionRunner runner) {
    return assertInstanceOf(ReturnToHomeController.class, runner.getController());
  }

  private static PhysicsEngine physicsFor(Drone drone) {
    PhysicsEngine physics = new GroundContactEngine(new OwnPhysicsEngine(List.of(new Gravity())));
    physics.addBody(drone);
    return physics;
  }

  private static void tick(MissionRunner runner, Drone drone, PhysicsEngine physics) {
    runner.update(DT);
    ControlCommand command = runner.getController().decide(drone, DT);
    drone.setThrottle(command.throttle());
    drone.setThrustDirection(command.direction());
    drone.update(DT);
    physics.step(DT);
  }

  private static double sidewaysToHome(Drone drone) {
    Vector3D position = drone.getPosition();
    return Math.hypot(position.x() - HOME.x(), position.y() - HOME.y());
  }

  @Test
  void sendsAFlyingDroneHomeWithTheReturnController() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    MissionRunner runner = longHover(q1);
    policy.watch(q1, runner, HOME);

    policy.onEvent(lowBattery("q1"));

    // ReturnToHomeController flies it home at the safe height
    assertEquals(HOME, returnOf(runner).getHome());
    assertEquals(SAFE_HEIGHT, returnOf(runner).getReturnAltitude());
    assertTrue(runner.getCurrentStep().isValidFor(q1));
    assertTrue(policy.isGoingHome("q1"));
    assertEquals(List.of("q1 RETURN_HOME to (2.0, 3.0)"), events.log);
  }

  @Test
  void aDroneAboveTheSafeHeightDoesNotDive() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 55));
    MissionRunner runner = longHover(q1);
    policy.watch(q1, runner, HOME);
    PhysicsEngine physics = physicsFor(q1);
    double startDistance = sidewaysToHome(q1);

    policy.onEvent(lowBattery("q1"));
    double lowest = q1.getPosition().z();
    for (int i = 0; i < THREE_SECONDS; i++) {
      tick(runner, q1, physics);
      lowest = Math.min(lowest, q1.getPosition().z());
    }

    assertTrue(lowest >= 55 - ALLOWED_DIP, "went down to " + lowest);
    assertTrue(sidewaysToHome(q1) < startDistance, "it is heading home");
  }

  @Test
  void flysAllTheWayHomeAndLands() {
    Drone q1 = drone("q1", HOME);
    MissionRunner runner = new MissionRunner(new MissionPlan(List.of(
        new TakeOffStep(10), new GoToStep(new Vector3D(15, 0, 10)), new HoverStep(1000))), q1);
    policy.watch(q1, runner, HOME);
    PhysicsEngine physics = physicsFor(q1);

    // Fly out until hovering at the far waypoint
    for (int i = 0; i < 6000 && !(runner.getCurrentStep() instanceof HoverStep); i++) {
      tick(runner, q1, physics);
    }
    policy.onEvent(lowBattery("q1"));
    double highest = 0;
    for (int i = 0; i < 12000 && !runner.isComplete(); i++) {
      tick(runner, q1, physics);
      highest = Math.max(highest, q1.getPosition().z());
    }

    assertTrue(runner.isComplete());
    assertTrue(q1.isLanded());
    assertEquals(HOME.x(), q1.getPosition().x(), ReturnToHomeController.ARRIVAL_DISTANCE);
    assertEquals(HOME.y(), q1.getPosition().y(), ReturnToHomeController.ARRIVAL_DISTANCE);
    assertTrue(highest >= SAFE_HEIGHT - ALLOWED_DIP, "climbed to " + highest);
  }

  @Test
  void landingAwayFromHomeStillFinishesTheTrip() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    MissionRunner runner = longHover(q1);
    policy.watch(q1, runner, HOME);
    policy.onEvent(lowBattery("q1"));
    MissionStep tripHome = runner.getCurrentStep();
    assertFalse(tripHome.isComplete(q1), "still flying");

    // Comes down softly far from home, as if the battery ran out low down
    q1.setPosition(new Vector3D(30, 40, 0));
    q1.onGroundContact(SOFT_TOUCHDOWN);

    assertTrue(q1.isLanded());
    assertTrue(tripHome.isComplete(q1), "a landed drone cannot fly on");
    runner.update(DT);
    assertTrue(runner.isComplete(), "the mission ends instead of hanging");
  }

  @Test
  void sendsADroneHomeThatTakesOffAgainWithALowBattery() {
    // 1 Wh at 300 W: 10.2 s at full throttle leaves 15 percent
    Drone q1 = new DroneBuilder(DroneType.QUADCOPTER, "q1").position(HOME).battery(1, 300).build();
    EventBus bus = new EventBus();
    q1.setEvents(bus);
    bus.subscribe(policy);
    q1.takeOff();
    q1.setThrottle(1);
    q1.update(10.2);
    q1.climbComplete();
    q1.onGroundContact(SOFT_TOUCHDOWN);
    bus.deliver();
    assertTrue(q1.getBatteryLevel() < 0.2);

    // A new mission on the same pad, watched again with its new runner
    MissionRunner runner = new MissionRunner(new MissionPlan(List.of(
        new TakeOffStep(10), new HoverStep(1000))), q1);
    policy.watch(q1, runner, HOME);
    runner.update(DT);
    bus.deliver();

    assertTrue(policy.isGoingHome("q1"));
    assertEquals(HOME, returnOf(runner).getHome());
    assertEquals(List.of("q1 RETURN_HOME to (2.0, 3.0)"), events.log);
  }

  @Test
  void unwatchAllForgetsEveryDroneAndPad() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    policy.watch(q1, longHover(q1), HOME);
    policy.onEvent(lowBattery("q1"));

    policy.unwatchAll();
    policy.onEvent(lowBattery("q1"));

    assertFalse(policy.isGoingHome("q1"));
    assertEquals(1, events.log.size());
    // A rebuilt drone with a new id may now use the same pad
    Drone rebuilt = drone("r1", HOME);
    policy.watch(rebuilt, longHover(rebuilt), HOME);
  }

  @Test
  void worksThroughTheEventBus() {
    EventBus bus = new EventBus();
    ReturnHomePolicy onBus = new ReturnHomePolicy(bus);
    bus.subscribe(onBus);
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    MissionRunner runner = longHover(q1);
    onBus.watch(q1, runner, HOME);

    bus.setTime(7);
    bus.publish(SimulationEventType.LOW_BATTERY, "q1", "19.9%");
    bus.deliver();

    // Uses the default safe height, and RETURN_HOME waits for the next delivery
    assertEquals(ReturnHomePolicy.DEFAULT_SAFE_HEIGHT, returnOf(runner).getReturnAltitude());
    assertEquals(1, bus.getPendingCount());
    assertEquals(0, bus.getFailedDeliveries());
  }

  @Test
  void sendsADroneHomeOnlyOncePerFlight() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    MissionRunner runner = longHover(q1);
    policy.watch(q1, runner, HOME);

    policy.onEvent(lowBattery("q1"));
    MissionStep firstTrip = runner.getCurrentStep();
    policy.onEvent(lowBattery("q1"));

    assertSame(firstTrip, runner.getCurrentStep());
    assertEquals(1, events.log.size());
  }

  @Test
  void landingOrCrashingEndsTheTripHome() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    policy.watch(q1, longHover(q1), HOME);
    policy.onEvent(lowBattery("q1"));

    policy.onEvent(new SimulationEvent(SimulationEventType.LANDED, 9, "q1"));
    assertFalse(policy.isGoingHome("q1"));

    policy.onEvent(lowBattery("q1"));
    policy.onEvent(new SimulationEvent(SimulationEventType.CRASHED, 9, "q1"));
    assertFalse(policy.isGoingHome("q1"));
    assertEquals(2, events.log.size());
  }

  @Test
  void sendsADroneHomeDuringTakeOff() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 2));
    q1.takeOff();
    assertTrue(q1.isTakingOff());
    policy.watch(q1, longHover(q1), HOME);

    policy.onEvent(lowBattery("q1"));

    assertTrue(policy.isGoingHome("q1"));
  }

  @Test
  void refusesAPlane() {
    Drone plane = new DroneBuilder(DroneType.FIXED_WING, "p1").build();

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> policy.watch(plane, longHover(plane), HOME));
    assertEquals("Return home only flies multirotors, so plane p1 cannot be watched",
        e.getMessage());
  }

  @Test
  void watchingAgainSteersTheNewRunnerNotTheOldOne() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    MissionRunner oldRunner = longHover(q1);
    policy.watch(q1, oldRunner, HOME);
    MissionStep oldStep = oldRunner.getCurrentStep();

    // A new mission gets a new runner
    MissionRunner newRunner = longHover(q1);
    policy.watch(q1, newRunner, HOME);
    policy.onEvent(lowBattery("q1"));

    assertSame(oldStep, oldRunner.getCurrentStep());
    assertEquals(HOME, returnOf(newRunner).getHome());
  }

  @Test
  void watchingAgainEndsTheOldTripHome() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    policy.watch(q1, longHover(q1), HOME);
    policy.onEvent(lowBattery("q1"));

    policy.watch(q1, longHover(q1), HOME);

    assertFalse(policy.isGoingHome("q1"));
  }

  @Test
  void ignoresADroneThatIsLanding() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    q1.land();
    MissionRunner runner = longHover(q1);
    policy.watch(q1, runner, HOME);

    policy.onEvent(lowBattery("q1"));

    assertFalse(policy.isGoingHome("q1"));
    assertTrue(events.log.isEmpty());
  }

  @Test
  void ignoresADroneOnTheGround() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 0));
    policy.watch(q1, longHover(q1), HOME);

    policy.onEvent(lowBattery("q1"));

    assertFalse(policy.isGoingHome("q1"));
  }

  @Test
  void ignoresAnUnwatchedDrone() {
    policy.onEvent(lowBattery("stranger"));

    assertFalse(policy.isGoingHome("stranger"));
    assertTrue(events.log.isEmpty());
  }

  @Test
  void ignoresOtherEvents() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    policy.watch(q1, longHover(q1), HOME);

    policy.onEvent(new SimulationEvent(SimulationEventType.ZONE_ENTERED, 1, "q1", "hospital"));

    assertFalse(policy.isGoingHome("q1"));
  }

  @Test
  void unwatchStopsIt() {
    Drone q1 = flying("q1", new Vector3D(30, 40, 10));
    policy.watch(q1, longHover(q1), HOME);
    policy.onEvent(lowBattery("q1"));

    policy.unwatch("q1");
    policy.unwatch("q1");
    policy.onEvent(lowBattery("q1"));

    assertFalse(policy.isGoingHome("q1"));
    assertEquals(1, events.log.size());
  }

  @Test
  void rejectsBadSettings() {
    assertThrows(NullPointerException.class, () -> new ReturnHomePolicy(null));
    assertThrows(IllegalArgumentException.class, () -> new ReturnHomePolicy(events, 0));
    assertThrows(IllegalArgumentException.class, () -> new ReturnHomePolicy(events, -5));
    assertThrows(IllegalArgumentException.class, () -> new ReturnHomePolicy(events, Double.NaN));
  }

  @Test
  void rejectsBadWatches() {
    Drone q1 = drone("q1", HOME);
    MissionRunner runner = longHover(q1);
    Vector3D underground = new Vector3D(2, 3, -1);
    Vector3D rooftop = new Vector3D(2, 3, 5);

    assertThrows(NullPointerException.class, () -> policy.watch(null, runner, HOME));
    assertThrows(NullPointerException.class, () -> policy.watch(q1, null, HOME));
    assertThrows(NullPointerException.class, () -> policy.watch(q1, runner, null));
    assertThrows(IllegalArgumentException.class, () -> policy.watch(q1, runner, underground));
    assertThrows(IllegalArgumentException.class, () -> policy.watch(q1, runner, rooftop));
  }

  @Test
  void rejectsAHomeThatTwoDronesWouldShare() {
    Drone q1 = drone("q1", HOME);
    Drone q2 = drone("q2", new Vector3D(10, 0, 0));
    policy.watch(q1, longHover(q1), HOME);
    // Closer than the two radii added
    double tooClose = q1.getRadius() + q2.getRadius() - 0.01;
    Vector3D besideHome = new Vector3D(HOME.x() + tooClose, HOME.y(), 0);

    assertThrows(IllegalArgumentException.class, () -> policy.watch(q2, longHover(q2), HOME));
    assertThrows(IllegalArgumentException.class,
        () -> policy.watch(q2, longHover(q2), besideHome));

    // Far enough apart, and the same drone may keep its own home
    policy.watch(q2, longHover(q2), new Vector3D(HOME.x() + tooClose + 0.02, HOME.y(), 0));
    policy.watch(q1, longHover(q1), HOME);
  }

  @Test
  void rejectsNullIds() {
    assertThrows(NullPointerException.class, () -> policy.onEvent(null));
    assertThrows(NullPointerException.class, () -> policy.unwatch(null));
    assertThrows(NullPointerException.class, () -> policy.isGoingHome(null));
  }

  @Test
  void rejectsHomesExactlyTwoRadiiApart() {
    Drone q1 = drone("q1", Vector3D.ZERO);
    Drone q2 = drone("q2", new Vector3D(10, 0, 0));
    policy.watch(q1, longHover(q1), Vector3D.ZERO);
    Vector3D touching = new Vector3D(q1.getRadius() + q2.getRadius(), 0, 0);
    assertThrows(IllegalArgumentException.class, () -> policy.watch(q2, longHover(q2), touching));
  }
}
