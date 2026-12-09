package dronesimulation.model.events;

import java.util.Objects;

/**
 * A listener that ignores every event (Null Object pattern).
 *
 * <p>Code that needs a {@link SimulationListener} can use it when nobody is listening, so it never
 * has to check for {@code null}. It still rejects a {@code null} event like any other listener.
 */
public final class NullSimulationListener implements SimulationListener {

  /** The single shared instance. */
  public static final NullSimulationListener INSTANCE = new NullSimulationListener();

  private NullSimulationListener() {
    // use INSTANCE
  }

  /**
   * Does nothing with the event.
   *
   * @param event the event, not {@code null}
   * @throws NullPointerException if the event is {@code null}
   */
  @Override
  public void onEvent(SimulationEvent event) {
    Objects.requireNonNull(event, "event must not be null");
  }
}
