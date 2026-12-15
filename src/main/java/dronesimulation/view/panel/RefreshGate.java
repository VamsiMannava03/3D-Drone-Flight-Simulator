package dronesimulation.view.panel;

import dronesimulation.model.engine.WorldSnapshot;

/**
 * Decides when the side panel's numbers are redrawn. Drawing every card, the chart and the
 * mission check sixty times a second costs the window frames, and nobody reads numbers that
 * fast, so they are redrawn at most every {@link #INTERVAL_NANOS} of real time. Anything that
 * changes what the panel says at once is shown straight away: a new event, the run going back
 * (a reset or a jump), a pause or resume, and a single step while paused.
 */
public final class RefreshGate {

  /** The shortest time between two redraws in the normal course of a run: a tenth of a second. */
  public static final long INTERVAL_NANOS = 100_000_000L;

  private long last;
  private boolean drawn;
  private double time;
  private int events;
  private boolean paused;

  /**
   * Says whether the panel should be redrawn for a snapshot, and if so remembers it as drawn.
   *
   * @param snapshot the snapshot about to be shown
   * @param nanos the real time now, from {@link System#nanoTime()}
   * @return true to redraw now
   */
  public boolean due(WorldSnapshot snapshot, long nanos) {
    boolean due = !drawn
        || nanos - last >= INTERVAL_NANOS
        || snapshot.time() < time
        || snapshot.events().size() != events
        || snapshot.paused() != paused
        || (snapshot.paused() && snapshot.time() != time);
    if (due) {
      drawn = true;
      last = nanos;
      time = snapshot.time();
      events = snapshot.events().size();
      paused = snapshot.paused();
    }
    return due;
  }
}
