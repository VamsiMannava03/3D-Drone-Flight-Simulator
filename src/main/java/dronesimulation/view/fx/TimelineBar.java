package dronesimulation.view.fx;

import dronesimulation.model.engine.FlightEvent;
import dronesimulation.view.panel.StatusLines;
import dronesimulation.view.panel.TimelineScale;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

/**
 * The timeline along the bottom of the window: the run so far as a track, with a mark for every
 * event and a playhead at the current time. Clicking or dragging on it jumps to that moment;
 * hovering an event names it.
 */
final class TimelineBar extends Pane {

  private static final double LEFT = 16;
  private static final double RIGHT = 150;
  private static final double TRACK_Y = 30;
  private static final double MIN_SPAN = 10;
  /** The least time between two jumps while dragging, so a long run does not lag. */
  private static final long DRAG_SEEK_NANOS = 30_000_000;
  private static final Color TRACK = Color.web("#1C2942");
  private static final Color PLAYED = Color.web("#0EA5E9");
  private static final Color TEXT = Color.web("#8B9BB4");

  private final Canvas canvas = new Canvas();
  private final DoubleConsumer onSeek;
  private List<FlightEvent> events = List.of();
  private double now;
  private double end;
  private double hoverX = -1;
  private long lastSeek;

  /**
   * Creates the timeline.
   *
   * @param onSeek called with the time to jump to, in seconds
   */
  TimelineBar(DoubleConsumer onSeek) {
    this.onSeek = onSeek;
    getStyleClass().add("timeline");
    setPrefHeight(56);
    setMinHeight(56);
    getChildren().add(canvas);
    canvas.widthProperty().bind(widthProperty());
    canvas.heightProperty().bind(heightProperty());
    canvas.widthProperty().addListener(o -> paint());
    canvas.setCursor(Cursor.HAND);
    canvas.setOnMousePressed(e -> seek(e.getX()));
    canvas.setOnMouseDragged(e -> {
      hoverX = e.getX();
      long nowNanos = System.nanoTime();
      if (nowNanos - lastSeek > DRAG_SEEK_NANOS) {
        lastSeek = nowNanos;
        seek(e.getX());
      }
    });
    canvas.setOnMouseReleased(e -> seek(e.getX()));
    canvas.setOnMouseMoved(e -> {
      hoverX = e.getX();
      paint();
    });
    canvas.setOnMouseExited(e -> {
      hoverX = -1;
      paint();
    });
  }

  /**
   * Shows where the run is.
   *
   * @param time the current time, in seconds
   * @param furthest the furthest the run has got, in seconds
   * @param known every event up to the furthest point
   */
  void update(double time, double furthest, List<FlightEvent> known) {
    now = time;
    end = furthest;
    events = known;
    paint();
  }

  private TimelineScale scale() {
    double width = Math.max(1, canvas.getWidth() - LEFT - RIGHT);
    return new TimelineScale(LEFT, width, Math.max(MIN_SPAN, end));
  }

  private void seek(double x) {
    double time = Math.min(end, scale().timeAt(x));
    onSeek.accept(time);
  }

  private void paint() {
    double w = canvas.getWidth();
    double h = canvas.getHeight();
    GraphicsContext g = canvas.getGraphicsContext2D();
    g.clearRect(0, 0, w, h);
    if (w < LEFT + RIGHT + 20) {
      return;
    }
    TimelineScale scale = scale();
    double x0 = scale.xOf(0);
    double xEnd = scale.xOf(end);
    double xNow = scale.xOf(now);
    double trackRight = LEFT + scale.width();
    g.setFill(TRACK);
    g.fillRect(x0, TRACK_Y - 3, trackRight - x0, 6);
    g.setFill(Color.web("#26344F"));
    g.fillRect(x0, TRACK_Y - 3, xEnd - x0, 6);
    g.setFill(PLAYED);
    g.fillRect(x0, TRACK_Y - 3, xNow - x0, 6);
    for (FlightEvent event : events) {
      boolean big = event.kind() == FlightEvent.Kind.CRASHED;
      double x = scale.xOf(event.time());
      g.setFill(Color.web(StatusLines.colourOf(event.kind())));
      double half = big ? 11 : 7;
      g.fillRect(Math.round(x) - 2, TRACK_Y - half, 4, half * 2);
    }
    double knob = Math.round(xNow);
    g.setFill(Color.web("#1A1C2C"));
    g.fillRect(knob - 6, TRACK_Y - 6, 15, 15);
    g.setFill(PLAYED);
    g.fillRect(knob - 8, TRACK_Y - 8, 16, 16);
    g.setFill(Color.WHITE);
    g.fillRect(knob - 5, TRACK_Y - 5, 10, 10);

    g.setFont(PixelFonts.body(15));
    g.setFill(TEXT);
    double span = scale.span();
    double step = span > 120 ? 30 : span > 50 ? 10 : 5;
    for (double t = 0; t <= span + 1e-9; t += step) {
      g.fillText(String.format(Locale.ROOT, "%.0f s", t), scale.xOf(t) - 6, h - 6);
    }
    g.setFont(PixelFonts.body(20));
    g.setFill(Color.WHITE);
    g.fillText(String.format(Locale.ROOT, "%.2f / %.2f s", now, end), trackRight + 18,
        TRACK_Y + 5);

    if (hoverX >= 0) {
      FlightEvent near = scale.eventNear(events, hoverX, 6);
      String text = near != null ? near.message().strip()
          : String.format(Locale.ROOT, "jump to %.2f s", Math.min(end, scale.timeAt(hoverX)));
      g.setFont(PixelFonts.body(16));
      double textW = text.length() * 6.2 + 14;
      double bx = Math.max(4, Math.min(w - textW - 4, hoverX - textW / 2));
      g.setFill(Color.web("#0B1220", 0.95));
      g.fillRect(bx, 2, textW, 18);
      g.setFill(near != null ? Color.web(StatusLines.colourOf(near.kind())) : Color.WHITE);
      g.fillText(text, bx + 7, 15);
    }
  }
}
