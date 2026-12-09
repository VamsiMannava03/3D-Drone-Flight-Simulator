package dronesimulation.model.events;

/**
 * Something that drones and the world can report events to, without knowing the simulation time
 * or the {@link EventBus} itself.
 *
 * <p>The publisher adds the current simulation time to each event. {@link EventBus} is the real
 * one; {@link NullEventPublisher} ignores everything, so a drone works without a bus.
 */
public interface EventPublisher {

  /**
   * Reports that something happened to a drone in the current step.
   *
   * @param type what happened, not {@code null}
   * @param droneId the id of the drone it happened to, not {@code null} or blank
   * @param details extra information for people, not {@code null} and on one line, may be empty
   * @throws NullPointerException if any argument is {@code null}
   * @throws IllegalArgumentException if the drone id is blank, or the drone id or details has a
   *     line break
   */
  void publish(SimulationEventType type, String droneId, String details);
}
