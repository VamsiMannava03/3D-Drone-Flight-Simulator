package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ReturnToHomeController.Phase;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.physics.AtmosphericDrag;
import dronesimulation.model.physics.DragArea;
import dronesimulation.model.physics.Gravity;
import dronesimulation.model.physics.GroundContactEngine;
import dronesimulation.model.physics.GustyWind;
import dronesimulation.model.physics.NoWind;
import dronesimulation.model.physics.OwnPhysicsEngine;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.PhysicsEngine;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.physics.StepClock;
import dronesimulation.model.physics.WindField;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * Flies {@link ReturnToHomeController} with real drones on the real physics engine, with ground
 * contact, drag and wind, in the order the simulation loop uses: decide, apply the command,
 * update the drone, step the physics.
 */
public class ReturnToHomeFlightTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final double SAFE_TOUCHDOWN = 0.6;

  /** The state before one step, and the phase the controller was in for it. */
  private record Point(double time, Vector3D position, Vector3D velocity, Phase phase) {
  }

  /**
   * A whole flight: every step, and the sinking speed at the start of the step in which the drone
   * touched down (close to, but not exactly, the speed the ground contact judged).
   */
  private record Flight(List<Point> points, double touchdownSpeed) {
    List<Point> in(Phase phase) {
      return points.stream().filter(p -> p.phase() == phase).toList();
    }
  }

  private static Quadcopter flyingQuadcopter(Vector3D at) {
    Quadcopter drone = new Quadcopter("q", 1.5, 30, 0.3, new DragArea(0.02, 0.05), at);
    drone.takeOff();
    drone.climbComplete();
    return drone;
  }

  private static Flight fly(ReturnToHomeController rth, Drone drone, WindField wind,
      StepClock clock, Consumer<Point> eachStep) {
    PhysicsEngine physics = new GroundContactEngine(new OwnPhysicsEngine(
        List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere(), wind))));
    physics.addBody(drone);
    List<Point> points = new ArrayList<>();
    double touchdown = Double.NaN;
    for (int i = 0; i < 12_000 && drone.isActive(); i++) {
      Vector3D velocity = drone.getVelocity();
      ControlCommand command = rth.decide(drone, DT);
      Point point = new Point(i * DT, drone.getPosition(), velocity, rth.phase());
      points.add(point);
      eachStep.accept(point);
      drone.setThrottle(command.throttle());
      drone.setThrustDirection(command.direction());
      drone.update(DT);
      physics.step(DT);
      clock.advance();
      if (!drone.isActive()) {
        touchdown = -velocity.z();
      }
    }
    return new Flight(points, touchdown);
  }

  private static Flight fly(ReturnToHomeController rth, Drone drone) {
    return fly(rth, drone, NoWind.INSTANCE, new StepClock(DT), p -> { });
  }

  private static double horizontalDistance(Vector3D a, Vector3D b) {
    return Math.hypot(a.x() - b.x(), a.y() - b.y());
  }

  private static void assertLandedSoftlyAt(Vector3D spot, Drone drone,
      ReturnToHomeController rth, Flight flight, double maxMiss) {
    assertTrue(drone.isLanded(), "state " + drone.getState().name());
    assertTrue(rth.hasArrived(drone));
    assertEquals(0, drone.getPosition().z(), 0);
    assertTrue(flight.touchdownSpeed() <= SAFE_TOUCHDOWN, "touchdown " + flight.touchdownSpeed());
    double miss = horizontalDistance(drone.getPosition(), spot);
    assertTrue(miss <= maxMiss, "missed by " + miss);
  }

  @Test
  public void aLowDroneClimbsThenFliesHomeAndLands() {
    Vector3D start = new Vector3D(30, 0, 2);
    Quadcopter drone = flyingQuadcopter(start);
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO);
    Flight flight = fly(rth, drone);

    List<Phase> order = new ArrayList<>();
    for (Point p : flight.points()) {
      if (order.isEmpty() || order.getLast() != p.phase()) {
        order.add(p.phase());
      }
    }
    assertEquals(List.of(Phase.CLIMB, Phase.RETURN, Phase.DESCEND), order);
    for (Point p : flight.in(Phase.CLIMB)) {
      assertTrue(horizontalDistance(p.position(), start) <= 0.1, "drifted at " + p.time());
    }
    for (Point p : flight.in(Phase.RETURN)) {
      assertTrue(p.position().z() >= 14.4, "sank to " + p.position().z());
      assertTrue(p.velocity().z() >= -0.1, "sinking at " + p.velocity().z());
    }
    assertEquals(15, flight.in(Phase.RETURN).getLast().position().z(), 0.1, "reached cruise");
    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, flight, 0.1);
    assertTrue(flight.points().getLast().time() < 40, "took " + flight.points().getLast().time());
  }

  @Test
  public void aDroneJustBesideHomeLandsWithoutClimbing() {
    Quadcopter drone = flyingQuadcopter(new Vector3D(0.6, 0, 2));
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO);
    Flight flight = fly(rth, drone);

    for (Point p : flight.points()) {
      assertTrue(p.position().z() <= 2.1, "climbed to " + p.position().z());
    }
    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, flight, 0.1);
    assertTrue(flight.points().getLast().time() < 7, "took " + flight.points().getLast().time());
  }

  @Test
  public void aDroneStillTakingOffHoldsInTheAirUntilItIsFlying() {
    Quadcopter drone = new Quadcopter("q", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
        new Vector3D(0.2, 0, 3));
    drone.takeOff();
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO);

    Flight flight = fly(rth, drone, NoWind.INSTANCE, new StepClock(DT), p -> {
      if (p.time() >= 10 && drone.isTakingOff()) {
        drone.climbComplete();
      }
    });

    for (Point p : flight.points()) {
      if (p.time() < 10) {
        assertEquals(Phase.CLIMB, p.phase(), "at " + p.time());
        assertEquals(3, p.position().z(), 0.1, "held its height at " + p.time());
      }
    }
    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, flight, 0.1);
    assertTrue(flight.points().getLast().time() < 20, "took " + flight.points().getLast().time());
  }

  @Test
  public void itComesDownFastThenSlowsForTheLastMetres() {
    Quadcopter drone = flyingQuadcopter(new Vector3D(0, 0, 15));
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO);
    Flight flight = fly(rth, drone);

    assertEquals(List.of(Phase.DESCEND), flight.points().stream().map(Point::phase).distinct()
        .toList());
    // The speed loop overshoots a little when it gets going (about 2.13 m/s here, up to about
    // 2.2 m/s after a climb) and lags a little after slowing down, so the speeds are checked with
    // some room.
    for (Point p : flight.points()) {
      double z = p.position().z();
      double vz = p.velocity().z();
      assertTrue(vz >= -2.2, "too fast: " + vz + " at " + z);
      if (z > 4 && z < 12) {
        assertEquals(-ReturnToHomeController.FAST_DESCENT_SPEED, vz, 0.15, "at " + z);
      }
      if (z < 2) {
        assertEquals(-ReturnToHomeController.LANDING_SPEED, vz, 0.1, "at " + z);
      }
    }
    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, flight, 0.1);
    assertTrue(flight.touchdownSpeed() >= 0.4, "touchdown " + flight.touchdownSpeed());
    assertTrue(flight.points().getLast().time() < 14, "took " + flight.points().getLast().time());
  }

  @Test
  public void aHighDroneKeepsItsHeightOnTheWayHome() {
    Quadcopter drone = flyingQuadcopter(new Vector3D(30, 0, 25));
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO);
    Flight flight = fly(rth, drone);

    assertTrue(flight.in(Phase.CLIMB).isEmpty());
    for (Point p : flight.in(Phase.RETURN)) {
      assertTrue(p.position().z() >= 24.9, "sank to " + p.position().z());
    }
    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, flight, 0.1);
  }

  @Test
  public void aHigherReturnAltitudeIsFlownAllTheWay() {
    Quadcopter drone = flyingQuadcopter(new Vector3D(30, 0, 2));
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO, 40,
        ControlGains.DEFAULT);
    Flight flight = fly(rth, drone);

    for (Point p : flight.in(Phase.RETURN)) {
      assertTrue(p.position().z() >= 39.4, "sank to " + p.position().z());
    }
    assertEquals(40, flight.in(Phase.RETURN).getLast().position().z(), 0.1);
    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, flight, 0.1);
  }

  @Test
  public void itLandsAtHomeInGustyWind() {
    for (long seed = 1; seed <= 3; seed++) {
      StepClock clock = new StepClock(DT);
      WindField wind = new GustyWind(new Vector3D(3, 1, 0), 1.5, 0.5, 2, seed, clock);
      Vector3D home = new Vector3D(-10, 5, 0);
      Vector3D start = new Vector3D(40, 10, 2);
      Quadcopter drone = flyingQuadcopter(start);
      ReturnToHomeController rth = new ReturnToHomeController(home);

      Flight flight = fly(rth, drone, wind, clock, p -> { });

      for (Point p : flight.in(Phase.CLIMB)) {
        assertTrue(horizontalDistance(p.position(), start) <= 0.2, "seed " + seed + " drifted");
      }
      for (Point p : flight.in(Phase.RETURN)) {
        assertTrue(p.position().z() >= 14.3, "seed " + seed + " sank to " + p.position().z());
      }
      assertEquals(15, flight.in(Phase.RETURN).getLast().position().z(), 0.1, "seed " + seed);
      assertLandedSoftlyAt(home, drone, rth, flight, 0.25);
    }
  }

  @Test
  public void aHomeInTheAirMeansLandingOnTheGroundBelowIt() {
    Vector3D home = new Vector3D(10, -5, 10);
    Quadcopter drone = flyingQuadcopter(new Vector3D(0, 0, 15));
    ReturnToHomeController rth = new ReturnToHomeController(home);

    assertLandedSoftlyAt(home, drone, rth, fly(rth, drone), 0.1);
  }

  @Test
  public void aHexacopterLandsAtHomeToo() {
    Drone drone = new DroneBuilder(DroneType.HEXACOPTER, "h")
        .position(new Vector3D(20, 20, 8)).build();
    drone.takeOff();
    drone.climbComplete();
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO);

    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, fly(rth, drone), 0.1);
  }

  @Test
  public void droppingThePayloadOnTheWayHomeDoesNotUpsetTheFlight() {
    Quadcopter drone = new Quadcopter("q", 1.5, 30, 0.3, new DragArea(0.02, 0.05),
        new Vector3D(30, 0, 15));
    drone.attachPayload(new Payload(1));
    drone.takeOff();
    drone.climbComplete();
    ReturnToHomeController rth = new ReturnToHomeController(Vector3D.ZERO);

    Flight flight = fly(rth, drone, NoWind.INSTANCE, new StepClock(DT), p -> {
      if (p.phase() == Phase.RETURN && p.time() >= 3 && drone.getPayload().isPresent()) {
        drone.releasePayload();
      }
    });

    assertTrue(drone.getPayload().isEmpty(), "was released");
    for (Point p : flight.in(Phase.RETURN)) {
      assertEquals(15, p.position().z(), 0.1, "at " + p.time());
    }
    assertLandedSoftlyAt(Vector3D.ZERO, drone, rth, flight, 0.1);
  }

  @Test
  public void twoDronesWithTheirOwnControllersLandAtTheirOwnHomes() {
    Vector3D homeA = new Vector3D(-20, 0, 0);
    Vector3D homeB = new Vector3D(30, 10, 0);
    Quadcopter a = flyingQuadcopter(new Vector3D(0, 0, 10));
    Quadcopter b = flyingQuadcopter(new Vector3D(5, 0, 3));
    ReturnToHomeController rthA = new ReturnToHomeController(homeA);
    ReturnToHomeController rthB = new ReturnToHomeController(homeB);
    PhysicsEngine physics = new GroundContactEngine(new OwnPhysicsEngine(
        List.of(new Gravity(), new AtmosphericDrag(new StandardAtmosphere()))));
    physics.addBody(a);
    physics.addBody(b);

    for (int i = 0; i < 12_000 && (a.isActive() || b.isActive()); i++) {
      for (Quadcopter drone : List.of(a, b)) {
        ControlCommand command = (drone == a ? rthA : rthB).decide(drone, DT);
        drone.setThrottle(command.throttle());
        drone.setThrustDirection(command.direction());
        drone.update(DT);
      }
      physics.step(DT);
    }

    assertTrue(rthA.hasArrived(a) && rthB.hasArrived(b));
    assertTrue(a.isLanded() && b.isLanded());
    assertEquals(0, a.getPosition().z(), 0);
    assertEquals(0, b.getPosition().z(), 0);
    assertTrue(horizontalDistance(a.getPosition(), homeA) <= 0.1, "a at " + a.getPosition());
    assertTrue(horizontalDistance(b.getPosition(), homeB) <= 0.1, "b at " + b.getPosition());
  }
}
