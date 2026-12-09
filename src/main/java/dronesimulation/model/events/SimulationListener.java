package dronesimulation.model.events;

/**
 * Something that wants to hear about simulation events (Observer pattern, FR15).
 *
 * <p>Examples are the event log panel, the console view and the return-home policy (FR16).
 * Listeners are called at the end of each step, once per event, in the order the events
 * happened. A listener that throws does not stop the simulation or the other listeners.
 */
@FunctionalInterface
public interface SimulationListener {

  /**
   * Called once for each event, at the end of the step it happened in.
   *
   * @param event the event, never {@code null}
   */
  void onEvent(SimulationEvent event);
}
