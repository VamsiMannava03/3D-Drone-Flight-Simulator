package dronesimulation.model.world;

import dronesimulation.model.drones.Drone;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.SimulationEventType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reports when drones enter or leave no-fly zones (FR14).
 *
 * <p>The simulation calls {@link #check(List)} once per step, after physics has moved the drones.
 * The monitor remembers which zones each drone was in on the last check, and publishes
 * {@link SimulationEventType#ZONE_ENTERED} or {@link SimulationEventType#ZONE_EXITED}, with the
 * zone id as details, only when that changes. A drone staying inside a zone reports nothing more.
 *
 * <p>Every drone is tracked, parked or flying, so a drone that starts inside a zone reports
 * {@code ZONE_ENTERED} on the first check. A crashed drone, or one no longer in the list, is
 * forgotten without any event. The monitor only reports: it never crashes or moves a drone.
 *
 * <p>Events come out in a fixed order: drones in list order, and for each drone, zones in the
 * order they were given.
 */
public class NoFlyZoneMonitor {

  private final List<NoFlyZone> zones;
  private final EventPublisher events;
  // Drone id to the ids of the zones it was inside on the last check
  private Map<String, List<String>> inside = new HashMap<>();

  /**
   * Creates a monitor for the given zones.
   *
   * @param zones the zones to watch, not {@code null}, with no {@code null} entries and no two
   *     zones with the same id; may be empty
   * @param events where zone events are published, not {@code null}
   * @throws NullPointerException if the list, a zone or the publisher is {@code null}
   * @throws IllegalArgumentException if two zones have the same id
   */
  public NoFlyZoneMonitor(List<NoFlyZone> zones, EventPublisher events) {
    Objects.requireNonNull(zones, "zones must not be null");
    this.events = Objects.requireNonNull(events, "events must not be null");
    List<NoFlyZone> copy = new ArrayList<>();
    for (NoFlyZone zone : zones) {
      Objects.requireNonNull(zone, "zones must not contain null");
      for (NoFlyZone other : copy) {
        if (other.id().equals(zone.id())) {
          throw new IllegalArgumentException("Zone id already used: " + zone.id());
        }
      }
      copy.add(zone);
    }
    this.zones = Collections.unmodifiableList(copy);
  }

  /**
   * Checks every drone against every zone and publishes an event for each zone a drone entered or
   * left since the last check.
   *
   * <p>Example: zone {@code "hospital"} has centre (0, 0), radius 50 and ceiling 120. Drone q1 was
   * at (100, 0, 30) on the last check and is now at (40, 0, 30). {@code check(List.of(q1))}
   * publishes {@code ZONE_ENTERED q1 "hospital"}. Checking again at the same spot publishes
   * nothing.
   *
   * @param drones the drones in the simulation, not {@code null}, with no {@code null} entries and
   *     no two drones with the same id
   * @throws NullPointerException if the list or any drone in it is {@code null}
   * @throws IllegalArgumentException if two drones have the same id
   */
  public void check(List<Drone> drones) {
    Objects.requireNonNull(drones, "drones must not be null");
    for (int i = 0; i < drones.size(); i++) {
      Drone drone = Objects.requireNonNull(drones.get(i), "drones must not contain null");
      for (int j = 0; j < i; j++) {
        if (drones.get(j).getId().equals(drone.getId())) {
          throw new IllegalArgumentException("Drone id listed twice: " + drone.getId());
        }
      }
    }

    // Built fresh each check, so crashed and removed drones drop out
    Map<String, List<String>> now = new HashMap<>();
    for (Drone drone : drones) {
      if (drone.isCrashed()) {
        continue;
      }
      List<String> before = inside.getOrDefault(drone.getId(), List.of());
      List<String> after = new ArrayList<>();
      for (NoFlyZone zone : zones) {
        boolean isIn = zone.contains(drone.getPosition());
        boolean wasIn = before.contains(zone.id());
        if (isIn) {
          after.add(zone.id());
        }
        if (isIn && !wasIn) {
          events.publish(SimulationEventType.ZONE_ENTERED, drone.getId(), zone.id());
        } else if (!isIn && wasIn) {
          events.publish(SimulationEventType.ZONE_EXITED, drone.getId(), zone.id());
        }
      }
      now.put(drone.getId(), after);
    }
    inside = now;
  }

  /**
   * Returns the zones a drone was inside on the last check, for status panels and policies.
   *
   * @param droneId the drone's id, not {@code null}
   * @return the zone ids in the order the zones were given; empty if the drone was in none, is
   *     crashed or was not checked
   * @throws NullPointerException if the id is {@code null}
   */
  public List<String> getZonesOf(String droneId) {
    Objects.requireNonNull(droneId, "droneId must not be null");
    return Collections.unmodifiableList(inside.getOrDefault(droneId, List.of()));
  }

  /**
   * Returns the zones being watched.
   *
   * @return the zones in the order they were given, unmodifiable
   */
  public List<NoFlyZone> getZones() {
    return zones;
  }
}
