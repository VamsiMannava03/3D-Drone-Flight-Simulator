package dronesimulation.model.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Collects simulation events during a step and hands them to every listener at the end of it
 * (Observer pattern, FR15).
 *
 * <p>During a step, drones and the world call {@link #publish(SimulationEvent)}. The simulation
 * calls {@link #deliver()} once at the end of the step. Each event then goes to each listener
 * exactly once: events in the order they were published, listeners in the order they subscribed.
 *
 * <p>A listener that throws a runtime exception is skipped for that event, and delivery carries
 * on, so one broken listener cannot stop the simulation or the other listeners. The bus counts
 * these failures.
 *
 * <p>An event published while events are being delivered, for example by a policy that reacts to
 * low battery, waits for the next call to {@link #deliver()}. Listeners added or removed during
 * delivery take effect from the next call as well.
 */
public class EventBus {

  private final List<SimulationListener> listeners = new ArrayList<>();
  private List<SimulationEvent> pending = new ArrayList<>();
  private int failedDeliveries;

  /**
   * Adds a listener. Adding the same listener twice does nothing, so it never hears an event
   * twice.
   *
   * @param listener the listener, not {@code null}
   * @throws NullPointerException if the listener is {@code null}
   */
  public void subscribe(SimulationListener listener) {
    Objects.requireNonNull(listener, "listener must not be null");
    if (!listeners.contains(listener)) {
      listeners.add(listener);
    }
  }

  /**
   * Removes a listener. Removing one that is not subscribed does nothing.
   *
   * @param listener the listener, not {@code null}
   * @throws NullPointerException if the listener is {@code null}
   */
  public void unsubscribe(SimulationListener listener) {
    Objects.requireNonNull(listener, "listener must not be null");
    listeners.remove(listener);
  }

  /**
   * Queues an event to be delivered at the end of the current step.
   *
   * @param event the event, not {@code null}
   * @throws NullPointerException if the event is {@code null}
   */
  public void publish(SimulationEvent event) {
    Objects.requireNonNull(event, "event must not be null");
    pending.add(event);
  }

  /**
   * Delivers every queued event to every listener, then empties the queue. Call it once at the end
   * of each step.
   */
  public void deliver() {
    // Swap the queue first so events published by listeners wait for the next step
    List<SimulationEvent> events = pending;
    pending = new ArrayList<>();
    List<SimulationListener> receivers = new ArrayList<>(listeners);

    for (SimulationEvent event : events) {
      for (SimulationListener listener : receivers) {
        try {
          listener.onEvent(event);
        } catch (RuntimeException e) {
          failedDeliveries++;
        }
      }
    }
  }

  /**
   * Returns how many events are waiting to be delivered.
   *
   * @return the number of queued events, not negative
   */
  public int getPendingCount() {
    return pending.size();
  }

  /**
   * Returns how many listeners are subscribed.
   *
   * @return the number of listeners, not negative
   */
  public int getListenerCount() {
    return listeners.size();
  }

  /**
   * Returns how many times a listener threw while handling an event.
   *
   * @return the number of failed deliveries since the bus was created, not negative
   */
  public int getFailedDeliveries() {
    return failedDeliveries;
  }
}
