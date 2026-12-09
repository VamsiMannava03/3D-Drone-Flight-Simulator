package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link EventBus}.
 */
class EventBusTest {

  /** Keeps every event it hears, and writes its name to a shared log. */
  private static class RecordingListener implements SimulationListener {

    private final String name;
    private final List<String> log;
    private final List<SimulationEvent> heard = new ArrayList<>();

    RecordingListener(String name, List<String> log) {
      this.name = name;
      this.log = log;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      heard.add(event);
      log.add(name + " " + event.type());
    }
  }

  /** Always throws, like a listener with a bug. */
  private static class FailingListener implements SimulationListener {

    @Override
    public void onEvent(SimulationEvent event) {
      throw new IllegalStateException("broken listener");
    }
  }

  /** Publishes a return-home event whenever it hears low battery, like the FR16 policy. */
  private static class ReactingListener implements SimulationListener {

    private final EventBus bus;

    ReactingListener(EventBus bus) {
      this.bus = bus;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      if (event.type() == SimulationEventType.LOW_BATTERY) {
        bus.publish(new SimulationEvent(SimulationEventType.RETURN_HOME, event.time(),
            event.droneId()));
      }
    }
  }

  /** Unsubscribes itself the first time it hears an event. */
  private static class OneTimeListener implements SimulationListener {

    private final EventBus bus;
    private int calls;

    OneTimeListener(EventBus bus) {
      this.bus = bus;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      calls++;
      bus.unsubscribe(this);
    }
  }

  private EventBus bus;
  private List<String> log;
  private SimulationEvent takeOff;
  private SimulationEvent lowBattery;

  @BeforeEach
  void setUp() {
    bus = new EventBus();
    log = new ArrayList<>();
    takeOff = new SimulationEvent(SimulationEventType.TOOK_OFF, 1, "q1");
    lowBattery = new SimulationEvent(SimulationEventType.LOW_BATTERY, 2, "q1", "20%");
  }

  @Test
  void startsEmpty() {
    assertEquals(0, bus.getListenerCount());
    assertEquals(0, bus.getPendingCount());
    assertEquals(0, bus.getFailedDeliveries());
  }

  @Test
  void holdsEventsUntilDeliver() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);

    bus.publish(takeOff);

    assertTrue(listener.heard.isEmpty());
    assertEquals(1, bus.getPendingCount());
  }

  @Test
  void deliversEachEventOnceAndEmptiesTheQueue() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);
    bus.publish(takeOff);

    bus.deliver();
    bus.deliver();

    assertEquals(List.of(takeOff), listener.heard);
    assertEquals(0, bus.getPendingCount());
  }

  @Test
  void deliversEventsInOrderToListenersInOrder() {
    bus.subscribe(new RecordingListener("a", log));
    bus.subscribe(new RecordingListener("b", log));
    bus.publish(takeOff);
    bus.publish(lowBattery);

    bus.deliver();

    assertEquals(List.of("a TOOK_OFF", "b TOOK_OFF", "a LOW_BATTERY", "b LOW_BATTERY"), log);
  }

  @Test
  void aFailingListenerDoesNotStopTheOthers() {
    RecordingListener before = new RecordingListener("before", log);
    RecordingListener after = new RecordingListener("after", log);
    bus.subscribe(before);
    bus.subscribe(new FailingListener());
    bus.subscribe(after);
    bus.publish(takeOff);
    bus.publish(lowBattery);

    bus.deliver();

    assertEquals(List.of(takeOff, lowBattery), before.heard);
    assertEquals(List.of(takeOff, lowBattery), after.heard);
    assertEquals(2, bus.getFailedDeliveries());
  }

  @Test
  void subscribingTwiceDeliversOnce() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);
    bus.subscribe(listener);
    bus.publish(takeOff);

    bus.deliver();

    assertEquals(1, bus.getListenerCount());
    assertEquals(List.of(takeOff), listener.heard);
  }

  @Test
  void anUnsubscribedListenerHearsNothing() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);
    bus.unsubscribe(listener);
    bus.publish(takeOff);

    bus.deliver();

    assertEquals(0, bus.getListenerCount());
    assertTrue(listener.heard.isEmpty());
  }

  @Test
  void unsubscribingAStrangerDoesNothing() {
    bus.subscribe(new RecordingListener("a", log));

    bus.unsubscribe(new RecordingListener("b", log));

    assertEquals(1, bus.getListenerCount());
  }

  @Test
  void eventsPublishedDuringDeliveryWaitForTheNextStep() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(new ReactingListener(bus));
    bus.subscribe(listener);
    bus.publish(lowBattery);

    bus.deliver();

    assertEquals(List.of(lowBattery), listener.heard);
    assertEquals(1, bus.getPendingCount());

    bus.deliver();

    assertEquals(SimulationEventType.RETURN_HOME, listener.heard.get(1).type());
    assertEquals(0, bus.getPendingCount());
  }

  @Test
  void aListenerRemovedDuringDeliveryStopsAtTheNextStep() {
    OneTimeListener oneTime = new OneTimeListener(bus);
    bus.subscribe(oneTime);
    bus.publish(takeOff);
    bus.publish(lowBattery);

    bus.deliver();
    bus.publish(takeOff);
    bus.deliver();

    // Hears both events of the first step, then nothing
    assertEquals(2, oneTime.calls);
    assertEquals(0, bus.getListenerCount());
  }

  @Test
  void deliveringWithNoListenersDropsTheEvents() {
    bus.publish(takeOff);

    bus.deliver();

    assertEquals(0, bus.getPendingCount());
  }

  @Test
  void rejectsNulls() {
    assertThrows(NullPointerException.class, () -> bus.subscribe(null));
    assertThrows(NullPointerException.class, () -> bus.unsubscribe(null));
    assertThrows(NullPointerException.class, () -> bus.publish(null));
  }
}
