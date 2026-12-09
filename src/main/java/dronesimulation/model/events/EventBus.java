package dronesimulation.model.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Collects simulation events during a step and hands them to every listener at the end of it
 * (Observer pattern, FR15).
 *
 * <p>At the start of each step the simulation calls {@link #setTime(double)}. During the step,
 * drones and the world call {@link #publish(SimulationEventType, String, String)}, and the bus
 * stamps each event with that time. At the end of the step the simulation calls
 * {@link #deliver()} once. Each event then goes to each listener exactly once: events in the order
 * they were published, listeners in the order they subscribed.
 *
 * <p>A listener that throws is skipped for that event and delivery carries on, so one broken
 * listener cannot stop the simulation or the other listeners. The bus counts these failures and
 * keeps the last one. Only a {@link VirtualMachineError}, such as running out of memory, is passed
 * on, since the program cannot safely continue after one. A {@link StackOverflowError} is the
 * exception: it is counted like any other failure, because the stack is free again once it
 * reaches the bus.
 *
 * <p>An event published during delivery, for example by a policy that reacts to low battery,
 * waits for the next call to {@link #deliver()}. A listener removed during delivery hears nothing
 * more, and one added during delivery starts hearing events from the next call.
 */
public class EventBus implements EventPublisher {

  private final List<SimulationListener> listeners = new ArrayList<>();
  private List<SimulationEvent> pending = new ArrayList<>();
  private double time;
  private boolean delivering;
  private int failedDeliveries;
  private Throwable lastFailure;

  /**
   * Sets the simulation time that new events are stamped with. The simulation calls it at the
   * start of every step.
   *
   * @param time the simulation time in seconds, not negative and finite
   * @throws IllegalArgumentException if the time is negative or not finite
   */
  public void setTime(double time) {
    if (!Double.isFinite(time) || time < 0) {
      throw new IllegalArgumentException("Time must be non-negative and finite but was " + time);
    }
    this.time = time;
  }

  /**
   * Returns the simulation time that new events are stamped with.
   *
   * @return the time in seconds, {@code 0} until {@link #setTime(double)} is called
   */
  public double getTime() {
    return time;
  }

  /**
   * Adds a listener. Adding the same listener object twice does nothing, so it never hears an
   * event twice. Two different listener objects are both added, even if they are equal.
   *
   * @param listener the listener, not {@code null}
   * @throws NullPointerException if the listener is {@code null}
   */
  public void subscribe(SimulationListener listener) {
    Objects.requireNonNull(listener, "listener must not be null");
    if (indexOf(listener) < 0) {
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
    int index = indexOf(listener);
    if (index >= 0) {
      listeners.remove(index);
    }
  }

  /**
   * Queues an event, stamped with the current simulation time, to be delivered at the end of the
   * step.
   *
   * @param type what happened, not {@code null}
   * @param droneId the id of the drone it happened to, not {@code null} or blank
   * @param details extra information for people, not {@code null} and on one line, may be empty
   * @throws NullPointerException if any argument is {@code null}
   * @throws IllegalArgumentException if the drone id is blank, or the drone id or details has a
   *     line break
   */
  @Override
  public void publish(SimulationEventType type, String droneId, String details) {
    pending.add(new SimulationEvent(type, time, droneId, details));
  }

  /**
   * Delivers every queued event to every listener, then empties the queue. Call it once at the end
   * of each step.
   *
   * @throws IllegalStateException if it is called by a listener while events are being delivered
   */
  public void deliver() {
    if (delivering) {
      throw new IllegalStateException("deliver() must not be called while delivering");
    }
    delivering = true;
    try {
      // Swap the queue first so events published by listeners wait for the next step
      List<SimulationEvent> events = pending;
      pending = new ArrayList<>();
      List<SimulationListener> receivers = new ArrayList<>(listeners);

      for (SimulationEvent event : events) {
        for (SimulationListener listener : receivers) {
          // Skip a listener that was removed earlier in this delivery
          if (indexOf(listener) >= 0) {
            deliverTo(listener, event);
          }
        }
      }
    } finally {
      delivering = false;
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

  /**
   * Returns what the most recent failing listener threw.
   *
   * @return the last failure, or empty if no listener has failed
   */
  public Optional<Throwable> getLastFailure() {
    return Optional.ofNullable(lastFailure);
  }

  private void deliverTo(SimulationListener listener, SimulationEvent event) {
    try {
      listener.onEvent(event);
    } catch (StackOverflowError e) {
      // The stack is free again here, so this one is safe to survive
      recordFailure(e);
    } catch (VirtualMachineError e) {
      throw e;
    } catch (RuntimeException | Error e) {
      recordFailure(e);
    }
  }

  private void recordFailure(Throwable failure) {
    failedDeliveries++;
    lastFailure = failure;
  }

  // Finds a listener by identity, not equals(), so equal listeners stay separate
  private int indexOf(SimulationListener listener) {
    for (int i = 0; i < listeners.size(); i++) {
      if (listeners.get(i) == listener) {
        return i;
      }
    }
    return -1;
  }
}
