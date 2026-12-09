package dronesimulation.model.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlCommand;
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
  private static final Vector3D HOME = new Vector3D(0, 0, 0);
  private static final double SAFE_HEIGHT = 20;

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

  private static MissionRunner longHover(Drone drone) {
    return new MissionRunner(new MissionPlan(List.of(new HoverStep(1000))), drone);
  }

  private static SimulationEvent lowBattery(String id) {
    return new SimulationEvent(SimulationEventType.LOW_BATTERY, 5, id, "19.9%");
  }

  private static Vector3D targetOf(MissionRunner runner) {
    MissionStep step = runner.getCurrentStep();
    return assertInstanceOf(GoToStep.class, step).getTarget();
  }

  @Test
  void sendsAFlyingDroneUpThenHome() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
    MissionRunner runner = longHover(q1);
    policy.watch(q1, runner, HOME);

    policy.onEvent(lowBattery("q1"));

    // First step climbs straight up to the safe height
    assertEquals(new Vector3D(30, 40, SAFE_HEIGHT), targetOf(runner));
    assertTrue(policy.isGoingHome("q1"));
    assertEquals(List.of("q1 RETURN_HOME to (0.0, 0.0)"), events.log);
  }

  @Test
  void aDroneAboveTheSafeHeightKeepsItsHeight() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 55));
    q1.takeOff();
    MissionRunner runner = longHover(q1);
    policy.watch(q1, runner, HOME);

    policy.onEvent(lowBattery("q1"));

    assertEquals(new Vector3D(30, 40, 55), targetOf(runner));
  }

  @Test
  void flysAllTheWayHomeAndLands() {
    Drone q1 = drone("q1", new Vector3D(2, 3, 0));
    MissionRunner runner = new MissionRunner(new MissionPlan(List.of(
        new TakeOffStep(10), new GoToStep(new Vector3D(15, 0, 10)), new HoverStep(1000))), q1);
    policy.watch(q1, runner, new Vector3D(2, 3, 0));
    PhysicsEngine physics = new GroundContactEngine(new OwnPhysicsEngine(List.of(new Gravity())));
    physics.addBody(q1);

    // Fly out until hovering at the far waypoint
    double highest = 0;
    for (int i = 0; i < 6000 && !(runner.getCurrentStep() instanceof HoverStep); i++) {
      tick(runner, q1, physics);
    }
    policy.onEvent(lowBattery("q1"));
    for (int i = 0; i < 12000 && !runner.isComplete(); i++) {
      tick(runner, q1, physics);
      highest = Math.max(highest, q1.getPosition().z());
    }

    assertTrue(runner.isComplete());
    assertTrue(q1.isLanded());
    assertEquals(2, q1.getPosition().x(), 0.5);
    assertEquals(3, q1.getPosition().y(), 0.5);
    assertTrue(highest >= SAFE_HEIGHT - 0.5, "climbed to " + highest);
  }

  private static void tick(MissionRunner runner, Drone drone, PhysicsEngine physics) {
    runner.update(DT);
    ControlCommand command = runner.getController().decide(drone, DT);
    drone.setThrottle(command.throttle());
    drone.setThrustDirection(command.direction());
    drone.update(DT);
    physics.step(DT);
  }

  @Test
  void worksThroughTheEventBus() {
    EventBus bus = new EventBus();
    ReturnHomePolicy onBus = new ReturnHomePolicy(bus);
    bus.subscribe(onBus);
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
    MissionRunner runner = longHover(q1);
    onBus.watch(q1, runner, HOME);

    bus.setTime(7);
    bus.publish(SimulationEventType.LOW_BATTERY, "q1", "19.9%");
    bus.deliver();

    // Uses the default safe height, and RETURN_HOME waits for the next delivery
    assertEquals(new Vector3D(30, 40, ReturnHomePolicy.DEFAULT_SAFE_HEIGHT), targetOf(runner));
    assertEquals(1, bus.getPendingCount());
    assertEquals(0, bus.getFailedDeliveries());
  }

  @Test
  void sendsADroneHomeOnlyOncePerFlight() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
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
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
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
    assertEquals(ReturnHomePolicy.TAKING_OFF, q1.getState().name());
    policy.watch(q1, longHover(q1), HOME);

    policy.onEvent(lowBattery("q1"));

    assertTrue(policy.isGoingHome("q1"));
  }

  @Test
  void theFlyingStateNameMatchesTheDrones() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
    q1.climbComplete();

    assertEquals(ReturnHomePolicy.FLYING, q1.getState().name());
  }

  @Test
  void ignoresADroneThatIsLanding() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
    q1.climbComplete();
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
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
    policy.watch(q1, longHover(q1), HOME);

    policy.onEvent(new SimulationEvent(SimulationEventType.ZONE_ENTERED, 1, "q1", "hospital"));

    assertFalse(policy.isGoingHome("q1"));
  }

  @Test
  void unwatchStopsIt() {
    Drone q1 = drone("q1", new Vector3D(30, 40, 10));
    q1.takeOff();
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
    Drone q1 = drone("q1", new Vector3D(0, 0, 0));
    MissionRunner runner = longHover(q1);

    assertThrows(NullPointerException.class, () -> policy.watch(null, runner, HOME));
    assertThrows(NullPointerException.class, () -> policy.watch(q1, null, HOME));
    assertThrows(NullPointerException.class, () -> policy.watch(q1, runner, null));
    Vector3D underground = new Vector3D(0, 0, -1);
    assertThrows(IllegalArgumentException.class, () -> policy.watch(q1, runner, underground));

    policy.watch(q1, runner, HOME);
    assertThrows(IllegalArgumentException.class, () -> policy.watch(q1, runner, HOME));
  }

  @Test
  void rejectsNullIds() {
    assertThrows(NullPointerException.class, () -> policy.onEvent(null));
    assertThrows(NullPointerException.class, () -> policy.unwatch(null));
    assertThrows(NullPointerException.class, () -> policy.isGoingHome(null));
  }
}
