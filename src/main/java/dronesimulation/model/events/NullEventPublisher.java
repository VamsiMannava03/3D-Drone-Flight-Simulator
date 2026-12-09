package dronesimulation.model.events;

/**
 * A publisher that ignores every event (Null Object pattern).
 *
 * <p>It is the default for a drone that is not connected to a bus, so the drone never has to
 * check for {@code null}. It still checks its arguments like the real publisher, so a bad event is
 * caught in tests even without a bus.
 */
public final class NullEventPublisher implements EventPublisher {

  /** The single shared instance. */
  public static final NullEventPublisher INSTANCE = new NullEventPublisher();

  private NullEventPublisher() {
    // use INSTANCE
  }

  /**
   * Checks the event and then ignores it.
   *
   * @param type what happened, not {@code null}
   * @param droneId the id of the drone it happened to, not {@code null} or blank
   * @param details extra information, not {@code null} and on one line, may be empty
   * @throws NullPointerException if any argument is {@code null}
   * @throws IllegalArgumentException if the drone id is blank, or the drone id or details has a
   *     line break
   */
  @Override
  public void publish(SimulationEventType type, String droneId, String details) {
    // Build it only to run the same checks as the real bus
    new SimulationEvent(type, 0, droneId, details);
  }
}
