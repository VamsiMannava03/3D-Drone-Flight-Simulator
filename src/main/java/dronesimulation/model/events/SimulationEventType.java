package dronesimulation.model.events;

/**
 * The kinds of things the simulation reports to its listeners (FR15).
 *
 * <p>Who publishes each kind: drone lifecycle, battery, payload and mission events come from the
 * drones and missions; collision and zone events come from the world; {@link #RETURN_HOME} comes
 * from the return-home policy. The physics engine never publishes events.
 */
public enum SimulationEventType {

  /** A drone started taking off. */
  TOOK_OFF,

  /** A drone touched down safely. */
  LANDED,

  /** A drone crashed, for example by hitting the ground too fast or colliding. */
  CRASHED,

  /**
   * A drone hit another drone or an obstacle. Every collision is also a crash, so each drone
   * involved gets a COLLISION followed by a {@link #CRASHED}. When two drones collide, that is
   * one COLLISION per drone, each naming the other drone in its details.
   */
  COLLISION,

  /** A drone's battery dropped below the low-battery threshold. */
  LOW_BATTERY,

  /** A drone's battery is empty, so it has no thrust. */
  BATTERY_DEPLETED,

  /** A drone released its payload, so it is now lighter. */
  PAYLOAD_DROPPED,

  /** A drone on the ground loaded a payload, so it is now heavier. */
  PAYLOAD_PICKED_UP,

  /** A drone refused a payload too heavy to fly with, and its mission ended there. */
  PAYLOAD_REFUSED,

  /** A drone finished one step of its mission. */
  MISSION_STEP_DONE,

  /** A drone finished the last step of its mission. */
  MISSION_COMPLETE,

  /** A drone entered a no-fly zone. */
  ZONE_ENTERED,

  /** A drone left a no-fly zone. */
  ZONE_EXITED,

  /** A policy sent a drone home, for example because its battery is low. */
  RETURN_HOME
}
