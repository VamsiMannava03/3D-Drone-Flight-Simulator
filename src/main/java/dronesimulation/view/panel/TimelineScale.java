package dronesimulation.view.panel;

import dronesimulation.model.engine.FlightEvent;
import java.util.List;

/**
 * The arithmetic of the timeline: where a time is drawn, which time a pixel stands for, and
 * which event is under the pointer. Kept apart from JavaFX so it can be tested without a window.
 *
 * @param left the x of time zero, in pixels
 * @param width the width of the track, in pixels, positive
 * @param span the time the whole track stands for, in seconds, positive
 */
public record TimelineScale(double left, double width, double span) {

  /**
   * Checks the scale.
   *
   * @throws IllegalArgumentException if the width or the span is not positive and finite
   */
  public TimelineScale {
    if (!(width > 0) || !(span > 0) || !Double.isFinite(width) || !Double.isFinite(span)) {
      throw new IllegalArgumentException(
          "width and span must be positive and finite but were " + width + " and " + span);
    }
  }

  /**
   * Returns where a time is drawn.
   *
   * @param time the time, in seconds
   * @return the x, in pixels
   */
  public double xOf(double time) {
    return left + time / span * width;
  }

  /**
   * Returns the time a pixel stands for, kept on the track.
   *
   * @param x the x, in pixels
   * @return the time, from 0 to the span, in seconds
   */
  public double timeAt(double x) {
    return Math.max(0, Math.min(span, (x - left) / width * span));
  }

  /**
   * Finds the event drawn nearest a pixel.
   *
   * @param events the events
   * @param x the x, in pixels
   * @param reach how far away, in pixels, an event may be
   * @return the nearest event, or {@code null} if none is within reach
   */
  public FlightEvent eventNear(List<FlightEvent> events, double x, double reach) {
    FlightEvent best = null;
    double bestDistance = reach;
    for (FlightEvent event : events) {
      double distance = Math.abs(xOf(event.time()) - x);
      if (distance <= bestDistance) {
        bestDistance = distance;
        best = event;
      }
    }
    return best;
  }
}
