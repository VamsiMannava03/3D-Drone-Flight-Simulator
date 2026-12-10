package dronesimulation.model.world;

import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.NullDrone;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.SimulationEventType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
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
 * <p>Only drones in the air (taking off, flying or landing) count, since a zone is airspace. A
 * drone parked inside a zone is not in it, so taking off there reports {@code ZONE_ENTERED}, and
 * landing or crashing there reports {@code ZONE_EXITED}. A drone that is no longer in the list
 * leaves every zone it was in. So each {@code ZONE_ENTERED} is matched by one
 * {@code ZONE_EXITED} once the drone leaves, lands, crashes or is removed. A {@link NullDrone}
 * stands for no drone and is ignored. The monitor only reports: it never crashes or moves a
 * drone.
 *
 * <p>Events come out in a fixed order: drones in list order, and for each drone, zones in the
 * order they were given. Drones that left the list come last, in the order they were listed
 * before.
 *
 * <p>A drone is judged by its centre on purpose. A zone marks where a drone must not fly, not
 * something it can hit, so its edge poking over the boundary does not count. Collisions with
 * obstacles count touching instead, because those are physical.
 *
 * <p>Zones are only checked at the end of each step, so a drone that crosses the very edge of a
 * zone within one step reports nothing. At our speeds a drone moves at most about 0.2 m per step,
 * so only a clip of the edge is missed.
 *
 * <p>If the publisher throws partway through a check, the monitor keeps what it knew before, so
 * the next check publishes those changes again. {@code EventBus} never throws for valid ids.
 */
public class NoFlyZoneMonitor {

  private final List<NoFlyZone> zones;
  private final EventPublisher events;
  // Drone id to the ids of the zones it was inside on the last check, in list order
  private Map<String, List<String>> inside = new LinkedHashMap<>();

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
      if (drone instanceof NullDrone) {
        continue;
      }
      for (int j = 0; j < i; j++) {
        Drone earlier = drones.get(j);
        if (!(earlier instanceof NullDrone) && earlier.getId().equals(drone.getId())) {
          throw new IllegalArgumentException("Drone id listed twice: " + drone.getId());
        }
      }
    }

    // Built fresh each check, so removed drones drop out
    Map<String, List<String>> now = new LinkedHashMap<>();
    for (Drone drone : drones) {
      if (drone instanceof NullDrone) {
        continue;
      }
      List<String> before = inside.getOrDefault(drone.getId(), List.of());
      List<String> after = zonesHolding(drone);
      publishChanges(drone.getId(), before, after);
      now.put(drone.getId(), after);
    }
    // A drone no longer listed leaves every zone it was in
    for (Map.Entry<String, List<String>> entry : inside.entrySet()) {
      if (!now.containsKey(entry.getKey())) {
        publishChanges(entry.getKey(), entry.getValue(), List.of());
      }
    }
    inside = now;
  }

  private List<String> zonesHolding(Drone drone) {
    List<String> found = new ArrayList<>();
    // Parked drones and wrecks are not in the air, so they are in no zone
    if (!drone.isActive()) {
      return found;
    }
    for (NoFlyZone zone : zones) {
      if (zone.contains(drone.getPosition())) {
        found.add(zone.id());
      }
    }
    return found;
  }

  private void publishChanges(String droneId, List<String> before, List<String> after) {
    for (NoFlyZone zone : zones) {
      boolean wasIn = before.contains(zone.id());
      boolean isIn = after.contains(zone.id());
      if (isIn && !wasIn) {
        events.publish(SimulationEventType.ZONE_ENTERED, droneId, zone.id());
      } else if (!isIn && wasIn) {
        events.publish(SimulationEventType.ZONE_EXITED, droneId, zone.id());
      }
    }
  }

  /**
   * Returns the zones a drone was inside on the last check, for status panels and policies.
   *
   * @param droneId the drone's id, not {@code null}
   * @return the zone ids in the order the zones were given, unmodifiable; empty if the drone was
   *     in none, was not in the air or was not checked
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
