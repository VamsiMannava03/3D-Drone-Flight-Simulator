package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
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

  /** Two of these with the same name are equal, but must still both hear events. */
  private record EqualListener(String name, List<String> log) implements SimulationListener {

    @Override
    public void onEvent(SimulationEvent event) {
      log.add(name);
    }
  }

  /** Throws whatever it is given, like a listener with a bug. */
  private static class ThrowingListener implements SimulationListener {

    private final RuntimeException runtime;
    private final Error error;

    ThrowingListener(RuntimeException runtime) {
      this.runtime = runtime;
      this.error = null;
    }

    ThrowingListener(Error error) {
      this.runtime = null;
      this.error = error;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      if (runtime != null) {
        throw runtime;
      }
      throw error;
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
        bus.publish(SimulationEventType.RETURN_HOME, event.droneId(), "");
      }
    }
  }

  /** Removes the given listener the first time it hears an event. */
  private static class RemovingListener implements SimulationListener {

    private final EventBus bus;
    private final SimulationListener target;
    private int calls;

    RemovingListener(EventBus bus, SimulationListener target) {
      this.bus = bus;
      this.target = target;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      calls++;
      bus.unsubscribe(target);
    }
  }

  /** Removes itself the first time it hears an event. */
  private static class SelfRemovingListener implements SimulationListener {

    private final EventBus bus;
    private int calls;

    SelfRemovingListener(EventBus bus) {
      this.bus = bus;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      calls++;
      bus.unsubscribe(this);
    }
  }

  /** Adds the given listener the first time it hears an event. */
  private static class AddingListener implements SimulationListener {

    private final EventBus bus;
    private final SimulationListener newcomer;

    AddingListener(EventBus bus, SimulationListener newcomer) {
      this.bus = bus;
      this.newcomer = newcomer;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      bus.subscribe(newcomer);
    }
  }

  /** Calls deliver() from inside delivery, which the bus must refuse. */
  private static class NestedDeliverListener implements SimulationListener {

    private final EventBus bus;

    NestedDeliverListener(EventBus bus) {
      this.bus = bus;
    }

    @Override
    public void onEvent(SimulationEvent event) {
      bus.deliver();
    }
  }

  private EventBus bus;
  private List<String> log;

  @BeforeEach
  void setUp() {
    bus = new EventBus();
    log = new ArrayList<>();
  }

  private void publishTakeOffAndLowBattery() {
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");
    bus.publish(SimulationEventType.LOW_BATTERY, "q1", "20%");
  }

  @Test
  void startsEmpty() {
    assertEquals(0, bus.getListenerCount());
    assertEquals(0, bus.getPendingCount());
    assertEquals(0, bus.getFailedDeliveries());
    assertTrue(bus.getLastFailure().isEmpty());
    assertEquals(0, bus.getTime(), 0);
  }

  @Test
  void stampsEventsWithTheCurrentTime() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);

    bus.setTime(2.5);
    bus.publish(SimulationEventType.LANDED, "q1", "pad 1");
    bus.deliver();

    SimulationEvent event = listener.heard.get(0);
    assertEquals(2.5, event.time(), 0);
    assertEquals(SimulationEventType.LANDED, event.type());
    assertEquals("q1", event.droneId());
    assertEquals("pad 1", event.details());
  }

  @Test
  void canGoBackToTimeZeroForAReset() {
    bus.setTime(5);
    bus.setTime(0);

    assertEquals(0, bus.getTime(), 0);
  }

  @Test
  void rejectsABadTime() {
    assertThrows(IllegalArgumentException.class, () -> bus.setTime(-0.01));
    assertThrows(IllegalArgumentException.class, () -> bus.setTime(Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> bus.setTime(Double.POSITIVE_INFINITY));
  }

  @Test
  void rejectsABadEventAndQueuesNothing() {
    assertThrows(NullPointerException.class, () -> bus.publish(null, "q1", ""));
    assertThrows(IllegalArgumentException.class,
        () -> bus.publish(SimulationEventType.LANDED, " ", ""));
    assertThrows(IllegalArgumentException.class,
        () -> bus.publish(SimulationEventType.LANDED, "q1", "two\nlines"));

    assertEquals(0, bus.getPendingCount());
  }

  @Test
  void holdsEventsUntilDeliver() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);

    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    assertTrue(listener.heard.isEmpty());
    assertEquals(1, bus.getPendingCount());
  }

  @Test
  void deliversEachEventOnceAndEmptiesTheQueue() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    bus.deliver();
    bus.deliver();

    assertEquals(1, listener.heard.size());
    assertEquals(0, bus.getPendingCount());
  }

  @Test
  void deliversEventsInOrderToListenersInOrder() {
    bus.subscribe(new RecordingListener("a", log));
    bus.subscribe(new RecordingListener("b", log));
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertEquals(List.of("a TOOK_OFF", "b TOOK_OFF", "a LOW_BATTERY", "b LOW_BATTERY"), log);
  }

  @Test
  void aListenerThrowingAnExceptionDoesNotStopTheOthers() {
    RuntimeException bug = new IllegalStateException("broken listener");
    RecordingListener before = new RecordingListener("before", log);
    RecordingListener after = new RecordingListener("after", log);
    bus.subscribe(before);
    bus.subscribe(new ThrowingListener(bug));
    bus.subscribe(after);
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertEquals(2, before.heard.size());
    assertEquals(2, after.heard.size());
    assertEquals(2, bus.getFailedDeliveries());
    assertSame(bug, bus.getLastFailure().orElseThrow());
  }

  @Test
  void aListenerThrowingAnErrorDoesNotStopTheOthers() {
    RecordingListener after = new RecordingListener("after", log);
    bus.subscribe(new ThrowingListener(new AssertionError("bad state")));
    bus.subscribe(after);
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertEquals(2, after.heard.size());
    assertInstanceOf(AssertionError.class, bus.getLastFailure().orElseThrow());
  }

  @Test
  void aStackOverflowInAListenerDoesNotStopTheOthers() {
    RecordingListener after = new RecordingListener("after", log);
    bus.subscribe(new ThrowingListener(new StackOverflowError()));
    bus.subscribe(after);
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertEquals(2, after.heard.size());
    assertInstanceOf(StackOverflowError.class, bus.getLastFailure().orElseThrow());
  }

  @Test
  void runningOutOfMemoryIsPassedOn() {
    bus.subscribe(new ThrowingListener(new OutOfMemoryError()));
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    assertThrows(OutOfMemoryError.class, () -> bus.deliver());
  }

  @Test
  void keepsTheLastFailure() {
    RuntimeException first = new IllegalStateException("first");
    RuntimeException second = new IllegalArgumentException("second");
    bus.subscribe(new ThrowingListener(first));
    bus.subscribe(new ThrowingListener(second));
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    bus.deliver();

    assertSame(second, bus.getLastFailure().orElseThrow());
  }

  @Test
  void subscribingTheSameListenerTwiceDeliversOnce() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);
    bus.subscribe(listener);
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    bus.deliver();

    assertEquals(1, bus.getListenerCount());
    assertEquals(1, listener.heard.size());
  }

  @Test
  void equalButSeparateListenersBothHearEvents() {
    EqualListener first = new EqualListener("same", log);
    EqualListener second = new EqualListener("same", log);
    bus.subscribe(first);
    bus.subscribe(second);
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    bus.deliver();

    assertEquals(first, second);
    assertEquals(2, bus.getListenerCount());
    assertEquals(List.of("same", "same"), log);
  }

  @Test
  void unsubscribeRemovesOnlyThatObject() {
    EqualListener first = new EqualListener("same", log);
    EqualListener second = new EqualListener("same", log);
    bus.subscribe(first);
    bus.subscribe(second);

    bus.unsubscribe(second);
    bus.unsubscribe(second);

    assertEquals(1, bus.getListenerCount());
  }

  @Test
  void anUnsubscribedListenerHearsNothing() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);
    bus.unsubscribe(listener);
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    bus.deliver();

    assertEquals(0, bus.getListenerCount());
    assertTrue(listener.heard.isEmpty());
  }

  @Test
  void eventsPublishedDuringDeliveryWaitForTheNextStep() {
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(new ReactingListener(bus));
    bus.subscribe(listener);
    bus.publish(SimulationEventType.LOW_BATTERY, "q1", "20%");

    bus.deliver();

    assertEquals(1, listener.heard.size());
    assertEquals(1, bus.getPendingCount());

    bus.deliver();

    assertEquals(SimulationEventType.RETURN_HOME, listener.heard.get(1).type());
    assertEquals(0, bus.getPendingCount());
  }

  @Test
  void aListenerRemovedDuringDeliveryHearsNothingMore() {
    RecordingListener victim = new RecordingListener("victim", log);
    RemovingListener remover = new RemovingListener(bus, victim);
    bus.subscribe(remover);
    bus.subscribe(victim);
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertTrue(victim.heard.isEmpty());
    assertEquals(2, remover.calls);
  }

  @Test
  void aListenerRemovingItselfHearsOnlyTheCurrentEvent() {
    SelfRemovingListener oneTime = new SelfRemovingListener(bus);
    bus.subscribe(oneTime);
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertEquals(1, oneTime.calls);
    assertEquals(0, bus.getListenerCount());
  }

  @Test
  void aListenerAddedDuringDeliveryStartsAtTheNextStep() {
    RecordingListener newcomer = new RecordingListener("new", log);
    bus.subscribe(new AddingListener(bus, newcomer));
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertTrue(newcomer.heard.isEmpty());

    bus.publish(SimulationEventType.LANDED, "q1", "");
    bus.deliver();

    assertEquals(1, newcomer.heard.size());
  }

  @Test
  void deliverCalledFromAListenerIsRefused() {
    RecordingListener after = new RecordingListener("after", log);
    bus.subscribe(new NestedDeliverListener(bus));
    bus.subscribe(after);
    publishTakeOffAndLowBattery();

    bus.deliver();

    assertEquals(2, after.heard.size());
    assertEquals(2, bus.getFailedDeliveries());
    assertInstanceOf(IllegalStateException.class, bus.getLastFailure().orElseThrow());
  }

  @Test
  void canDeliverAgainAfterAPassedOnError() {
    ThrowingListener fatal = new ThrowingListener(new OutOfMemoryError());
    bus.subscribe(fatal);
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");
    assertThrows(OutOfMemoryError.class, () -> bus.deliver());

    bus.unsubscribe(fatal);
    RecordingListener listener = new RecordingListener("a", log);
    bus.subscribe(listener);
    bus.publish(SimulationEventType.LANDED, "q1", "");
    bus.deliver();

    assertEquals(1, listener.heard.size());
  }

  @Test
  void deliveringWithNoListenersDropsTheEvents() {
    bus.publish(SimulationEventType.TOOK_OFF, "q1", "");

    bus.deliver();

    assertEquals(0, bus.getPendingCount());
  }

  @Test
  void rejectsNullListeners() {
    assertThrows(NullPointerException.class, () -> bus.subscribe(null));
    assertThrows(NullPointerException.class, () -> bus.unsubscribe(null));
  }

  @Test
  void isAnEventPublisher() {
    EventPublisher publisher = bus;
    publisher.publish(SimulationEventType.ZONE_ENTERED, "q1", "hospital");

    assertEquals(1, bus.getPendingCount());
    assertFalse(bus.getLastFailure().isPresent());
  }

  @Test
  public void givesBackTheTimeItWasSet() {
    EventBus bus = new EventBus();
    bus.setTime(12.5);
    assertEquals(12.5, bus.getTime());
  }
}
