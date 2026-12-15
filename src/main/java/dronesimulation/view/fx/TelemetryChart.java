package dronesimulation.view.fx;

import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.TelemetryHistory;
import java.util.List;
import java.util.Locale;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;

/**
 * A small live chart of the last 30 seconds: the selected drone's altitude (solid, its colour)
 * and speed (dashed), or every drone's altitude when none is selected. It only reads snapshots.
 */
final class TelemetryChart extends Pane {

  private static final Color GRID = Color.web("#1C2942");
  private static final Color TEXT = Color.web("#8B9BB4");
  private static final Color SPEED = Color.web("#E2E8F0", 0.85);
  private static final double LEFT = 30;
  private static final double BOTTOM = 16;
  private static final double TOP = 18;

  private final DroneSelection selection;
  private final DronePalette palette;
  private final TelemetryHistory history = new TelemetryHistory();
  private final Canvas canvas = new Canvas();
  private double now;

  /**
   * Creates the chart.
   *
   * @param selection the selected drone, whose lines are drawn
   * @param palette gives each drone its colour
   */
  TelemetryChart(DroneSelection selection, DronePalette palette) {
    this.selection = selection;
    this.palette = palette;
    getStyleClass().add("card");
    setPrefHeight(150);
    setMinHeight(120);
    getChildren().add(canvas);
    canvas.widthProperty().bind(widthProperty());
    canvas.heightProperty().bind(heightProperty());
    canvas.widthProperty().addListener(o -> paint());
    canvas.heightProperty().addListener(o -> paint());
    selection.onChange(id -> paint());
  }

  /**
   * Adds a snapshot to the history without redrawing; call it for every snapshot, so no sample
   * is missed even when the chart is redrawn less often.
   *
   * @param snapshot the snapshot
   */
  void record(WorldSnapshot snapshot) {
    now = snapshot.time();
    history.add(snapshot);
  }

  /** Redraws the chart from the history. */
  void draw() {
    paint();
  }

  private void paint() {
    double w = canvas.getWidth();
    double h = canvas.getHeight();
    GraphicsContext g = canvas.getGraphicsContext2D();
    g.clearRect(0, 0, w, h);
    double plotW = w - LEFT - 10;
    double plotH = h - TOP - BOTTOM;
    if (plotW <= 10 || plotH <= 10) {
      return;
    }
    String id = selection.get();
    List<String> shown = id != null && history.drones().contains(id) ? List.of(id)
        : history.drones();
    double top = 10;
    for (String drone : shown) {
      for (TelemetryHistory.Sample s : history.of(drone)) {
        top = Math.max(top, Math.max(s.altitude(), id != null ? s.speed() : 0));
      }
    }
    top = Math.ceil(top / 10) * 10;
    double start = Math.max(0, now - TelemetryHistory.WINDOW);
    double span = TelemetryHistory.WINDOW;

    g.setFont(PixelFonts.body(15));
    g.setLineWidth(1);
    for (int i = 0; i <= 2; i++) {
      double v = top * i / 2;
      double y = TOP + plotH - v / top * plotH;
      g.setStroke(GRID);
      g.strokeLine(LEFT, Math.round(y) + 0.5, LEFT + plotW, Math.round(y) + 0.5);
      g.setFill(TEXT);
      g.fillText(String.format(Locale.ROOT, "%.0f", v), 4, y + 3);
    }
    g.fillText(String.format(Locale.ROOT, "%.0f s", start), LEFT, h - 3);
    g.fillText(String.format(Locale.ROOT, "%.0f s", start + span), LEFT + plotW - 26, h - 3);

    g.setLineCap(StrokeLineCap.SQUARE);
    for (String drone : shown) {
      List<TelemetryHistory.Sample> line = history.of(drone);
      Color colour = colour(drone);
      g.setStroke(colour);
      g.setLineWidth(id != null ? 2.2 : 1.6);
      g.setLineDashes();
      stroke(g, line, true, start, span, top, plotW, plotH);
      if (id != null) {
        g.setStroke(SPEED);
        g.setLineWidth(1.2);
        g.setLineDashes(4, 4);
        stroke(g, line, false, start, span, top, plotW, plotH);
        g.setLineDashes();
      }
    }
    g.setFill(TEXT);
    g.setFont(PixelFonts.body(16));
    if (id != null && !history.of(id).isEmpty()) {
      TelemetryHistory.Sample last = history.of(id).get(history.of(id).size() - 1);
      g.setFill(colour(id));
      g.fillText(String.format(Locale.ROOT, "\u2014 altitude %.1f m", last.altitude()), LEFT, 12);
      g.setFill(SPEED);
      g.fillText(String.format(Locale.ROOT, "- - speed %.1f m/s", last.speed()),
          LEFT + plotW / 2, 12);
    } else {
      g.fillText("Altitude of every drone (m)  \u00B7  select one for its speed", LEFT, 12);
    }
  }

  private void stroke(GraphicsContext g, List<TelemetryHistory.Sample> line, boolean altitude,
      double start, double span, double top, double plotW, double plotH) {
    if (line.size() < 2) {
      return;
    }
    g.beginPath();
    boolean first = true;
    for (TelemetryHistory.Sample s : line) {
      double x = LEFT + (s.time() - start) / span * plotW;
      double v = altitude ? s.altitude() : s.speed();
      double y = TOP + plotH - Math.min(v, top) / top * plotH;
      if (first) {
        g.moveTo(x, y);
        first = false;
      } else {
        g.lineTo(x, y);
      }
    }
    g.stroke();
  }

  private Color colour(String droneId) {
    int rgb = palette.colourOf(droneId);
    return Color.rgb((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
  }
}
