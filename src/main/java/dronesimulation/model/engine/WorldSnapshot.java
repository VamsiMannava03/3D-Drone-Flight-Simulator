package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.world.NoFlyZone;
import java.util.List;
import java.util.Objects;

/**
 * A read-only copy of the whole simulation at one moment, for the views.
 *
 * @param time the simulated time, in seconds
 * @param steps how many fixed steps have run since the start or the last reset
 * @param paused whether the simulation is paused
 * @param timeScale how many simulated seconds pass per real second
 * @param drones every drone, in the order the scenario lists them
 * @param obstacles the scenario's obstacles, such as buildings; they do not move
 * @param events everything that has happened to the drones so far, oldest first
 * @param zones the scenario's no-fly zones; they do not move
 * @param wind the air velocity in m/s, steady wind plus the gust of the moment, measured
 *     {@value #WIND_HEIGHT} m up, where the ground no longer slows the gusts; zero in calm air
 * @param parcels where the payloads dropped so far came down, on the ground, oldest first
 */
public record WorldSnapshot(double time, long steps, boolean paused, double timeScale,
    List<DroneSnapshot> drones, List<Obstacle> obstacles, List<FlightEvent> events,
    List<NoFlyZone> zones, Vector3D wind, List<Vector3D> parcels) {

  /** The height in metres at which {@link #wind()} is measured. */
  public static final double WIND_HEIGHT = 20;

  /**
   * Copies the lists so the snapshot cannot change.
   *
   * @throws NullPointerException if a list, an element or the wind is {@code null}
   */
  public WorldSnapshot {
    drones = List.copyOf(drones);
    obstacles = List.copyOf(obstacles);
    events = List.copyOf(events);
    zones = List.copyOf(zones);
    Objects.requireNonNull(wind, "wind");
    parcels = List.copyOf(parcels);
  }

  /**
   * A snapshot of a world where no payload has been dropped.
   *
   * @param time the simulated time, in seconds
   * @param steps how many fixed steps have run
   * @param paused whether the simulation is paused
   * @param timeScale how many simulated seconds pass per real second
   * @param drones every drone
   * @param obstacles the scenario's obstacles
   * @param events everything that has happened so far, oldest first
   * @param zones the scenario's no-fly zones
   * @param wind the air velocity {@value #WIND_HEIGHT} m up, in m/s
   */
  public WorldSnapshot(double time, long steps, boolean paused, double timeScale,
      List<DroneSnapshot> drones, List<Obstacle> obstacles, List<FlightEvent> events,
      List<NoFlyZone> zones, Vector3D wind) {
    this(time, steps, paused, timeScale, drones, obstacles, events, zones, wind, List.of());
  }

  /**
   * A snapshot of a world in calm air.
   *
   * @param time the simulated time, in seconds
   * @param steps how many fixed steps have run
   * @param paused whether the simulation is paused
   * @param timeScale how many simulated seconds pass per real second
   * @param drones every drone
   * @param obstacles the scenario's obstacles
   * @param events everything that has happened so far, oldest first
   * @param zones the scenario's no-fly zones
   */
  public WorldSnapshot(double time, long steps, boolean paused, double timeScale,
      List<DroneSnapshot> drones, List<Obstacle> obstacles, List<FlightEvent> events,
      List<NoFlyZone> zones) {
    this(time, steps, paused, timeScale, drones, obstacles, events, zones, Vector3D.ZERO);
  }

  /**
   * A snapshot of a world with no no-fly zones.
   *
   * @param time the simulated time, in seconds
   * @param steps how many fixed steps have run
   * @param paused whether the simulation is paused
   * @param timeScale how many simulated seconds pass per real second
   * @param drones every drone
   * @param obstacles the scenario's obstacles
   * @param events everything that has happened so far, oldest first
   */
  public WorldSnapshot(double time, long steps, boolean paused, double timeScale,
      List<DroneSnapshot> drones, List<Obstacle> obstacles, List<FlightEvent> events) {
    this(time, steps, paused, timeScale, drones, obstacles, events, List.of());
  }

  /**
   * A snapshot with no events yet.
   *
   * @param time the simulated time, in seconds
   * @param steps how many fixed steps have run
   * @param paused whether the simulation is paused
   * @param timeScale how many simulated seconds pass per real second
   * @param drones every drone
   * @param obstacles the scenario's obstacles
   */
  public WorldSnapshot(double time, long steps, boolean paused, double timeScale,
      List<DroneSnapshot> drones, List<Obstacle> obstacles) {
    this(time, steps, paused, timeScale, drones, obstacles, List.of());
  }
}
