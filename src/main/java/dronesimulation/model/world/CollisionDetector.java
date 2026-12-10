package dronesimulation.model.world;

import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.NullDrone;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.obstacles.ObstacleField;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Finds drones that hit an obstacle or another drone, and crashes them (FR13).
 *
 * <p>The simulation calls {@link #check(List)} once per step, after physics has moved the drones.
 * Drones are treated as spheres of {@link Drone#getRadius()}. Two shapes collide when they touch.
 *
 * <ul>
 *   <li>A drone in the air (taking off, flying or landing) collides with every obstacle it
 *       touches.
 *   <li>Two drones collide when they touch and at least one is in the air, so a drone flying into
 *       a parked one crashes both. Two parked drones never collide.
 *   <li>A crashed drone is a wreck and is ignored, so other drones pass through it.
 *   <li>A {@link NullDrone} stands for no drone and is ignored.
 * </ul>
 *
 * <p>Obstacles are never landing spots. A drone parked touching an obstacle, such as on a
 * rooftop, crashes as soon as it takes off, and one that lands on a roof crashes too. The same goes
 * for drones parked side by side: if they touch, both crash as soon as one takes off. Drones must
 * start and land on the ground, clear of obstacles and of each other (further apart than the sum
 * of their radii).
 *
 * <p>Hits are only checked at the end of each step, so a drone moving more than about its own
 * size in one step could pass through a thin obstacle. At our speeds and the 0.01 s step a drone
 * moves a few centimetres per step, so this does not happen.
 *
 * <p>For each drone involved the detector publishes one {@link SimulationEventType#COLLISION} per
 * obstacle or drone it hit, naming what it hit, then calls {@link Drone#crash()} on it once. The
 * drone reports its own {@link SimulationEventType#CRASHED}. All collisions are found before any
 * drone is crashed, so the result does not depend on the order of the drones. The events are then
 * published and the drones crashed one drone at a time, so a publisher that throws partway through
 * leaves the drones before it crashed and the rest still flying. {@code EventBus} never throws for
 * valid drone ids.
 */
public class CollisionDetector {

  /** Start of the details for a drone that hit an obstacle, followed by the obstacle id. */
  public static final String HIT_OBSTACLE = "hit obstacle ";

  /** Start of the details for a drone that hit another drone, followed by that drone's id. */
  public static final String HIT_DRONE = "hit drone ";

  private final ObstacleField obstacles;
  private final EventPublisher events;

  /**
   * Creates a detector.
   *
   * @param obstacles the obstacles drones can hit, not {@code null}
   * @param events where collision events are published, not {@code null}
   * @throws NullPointerException if either argument is {@code null}
   */
  public CollisionDetector(ObstacleField obstacles, EventPublisher events) {
    this.obstacles = Objects.requireNonNull(obstacles, "obstacles must not be null");
    this.events = Objects.requireNonNull(events, "events must not be null");
  }

  /**
   * Finds every collision among the drones, publishes the events and crashes the drones involved.
   *
   * <p>Example: q1 is flying at (0, 0, 10) with radius 0.5 inside a box obstacle {@code "b3"},
   * and q2 is flying far away. {@code check(List.of(q1, q2))} publishes
   * {@code COLLISION q1 "hit obstacle b3"}, crashes q1 and returns {@code ["q1"]}.
   *
   * @param drones the drones to check, not {@code null}, with no {@code null} entries and no drone
   *     id listed twice
   * @return the ids of the drones crashed by this call, in the order of {@code drones}; empty if
   *     there was no collision
   * @throws NullPointerException if the list or any drone in it is {@code null}
   * @throws IllegalArgumentException if two drones in the list have the same id
   */
  public List<String> check(List<Drone> drones) {
    Objects.requireNonNull(drones, "drones must not be null");
    for (int i = 0; i < drones.size(); i++) {
      Drone drone = Objects.requireNonNull(drones.get(i), "drones must not contain null");
      if (drone instanceof NullDrone) {
        continue;
      }
      // A shared id would make "hit drone q1" ambiguous, and the same drone would hit itself
      for (int j = 0; j < i; j++) {
        Drone earlier = drones.get(j);
        if (!(earlier instanceof NullDrone) && earlier.getId().equals(drone.getId())) {
          throw new IllegalArgumentException("Drone id listed twice: " + drone.getId());
        }
      }
    }

    // hits.get(i) lists what drones.get(i) touched this step
    List<List<String>> hits = new ArrayList<>();
    for (int i = 0; i < drones.size(); i++) {
      hits.add(new ArrayList<>());
    }
    findObstacleHits(drones, hits);
    findDroneHits(drones, hits);

    List<String> crashed = new ArrayList<>();
    for (int i = 0; i < drones.size(); i++) {
      if (hits.get(i).isEmpty()) {
        continue;
      }
      Drone drone = drones.get(i);
      for (String details : hits.get(i)) {
        events.publish(SimulationEventType.COLLISION, drone.getId(), details);
      }
      drone.crash();
      crashed.add(drone.getId());
    }
    return crashed;
  }

  private void findObstacleHits(List<Drone> drones, List<List<String>> hits) {
    for (int i = 0; i < drones.size(); i++) {
      Drone drone = drones.get(i);
      if (!drone.isActive()) {
        continue;
      }
      // Every obstacle it touches, not just the first
      for (Obstacle obstacle : obstacles.getObstacles()) {
        if (obstacle.collidesWith(drone.getPosition(), drone.getRadius())) {
          hits.get(i).add(HIT_OBSTACLE + obstacle.getId());
        }
      }
    }
  }

  private void findDroneHits(List<Drone> drones, List<List<String>> hits) {
    // Check each pair once
    for (int i = 0; i < drones.size(); i++) {
      Drone first = drones.get(i);
      for (int j = i + 1; j < drones.size(); j++) {
        Drone second = drones.get(j);
        if (touch(first, second)) {
          hits.get(i).add(HIT_DRONE + second.getId());
          hits.get(j).add(HIT_DRONE + first.getId());
        }
      }
    }
  }

  private static boolean touch(Drone first, Drone second) {
    if (first instanceof NullDrone || second instanceof NullDrone) {
      return false;
    }
    if (first.isCrashed() || second.isCrashed()) {
      return false;
    }
    // Two parked drones never collide
    if (!first.isActive() && !second.isActive()) {
      return false;
    }
    double distance = first.getPosition().subtract(second.getPosition()).magnitude();
    return distance <= first.getRadius() + second.getRadius();
  }
}
