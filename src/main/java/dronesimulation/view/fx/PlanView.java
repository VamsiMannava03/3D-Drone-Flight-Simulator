package dronesimulation.view.fx;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.obstacles.BoxObstacle;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.SphereObstacle;
import dronesimulation.model.world.NoFlyZone;
import dronesimulation.view.Bounds2D;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.WindLabel;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * A 2D view of the world from above or from the south side, with a grid in metres. It fits
 * itself to everything it has seen, and draws buildings, trails and drones. While it is not in
 * the window, it keeps its trails up to date but does not paint.
 */
public final class PlanView extends Pane {

  /** Which way the view looks. */
  public enum Projection {
    /** From above: x across, y up. */
    TOP("Top view", "x (m)", "y (m)"),
    /** From the south: x across, height up. */
    SIDE("Side view", "x (m)", "z (m)");

    private final String title;
    private final String hLabel;
    private final String vLabel;

    Projection(String title, String hLabel, String vLabel) {
      this.title = title;
      this.hLabel = hLabel;
      this.vLabel = vLabel;
    }

    double h(Vector3D p) {
      return p.x();
    }

    double v(Vector3D p) {
      return this == TOP ? p.y() : p.z();
    }
  }

  private static final int TRAIL_LENGTH = 800;
  /** How far round the centre the view always shows, in m, even with nothing in it. */
  private static final double EMPTY_AREA = 20;
  private static final double PICK_RADIUS = 16;
  private static final double MIN_SPAN = 10;
  private static final double PADDING = 0.08;
  private static final double LEFT = 52;
  private static final double RIGHT = 16;
  private static final double TOP = 34;
  private static final double BOTTOM = 40;
  // the window's pixel palette
  private static final Color BACKGROUND = Color.web("#1A1C2C");
  private static final Color GRID = Color.web("#29304A");
  private static final Color AXIS_TEXT = Color.web("#94B0C2");
  private static final Color GROUND = Color.web("#3D2C24");
  private static final Color GROUND_LINE = Color.web("#5DB83F");
  /** No-fly zones: a see-through red, with a brighter dashed edge. */
  private static final Color ZONE_FILL = Color.web("#E04A5F", 0.18);
  private static final Color ZONE_EDGE = Color.web("#FF6B7F");
  private static final Color BUILDING = Color.web("#566C86");
  private static final Color HOUSE_WALL = Color.web("#C2A37A");
  private static final Color HOUSE_ROOF = Color.web("#B13E53");
  private static final Color SHOP_WALL = Color.web("#F2E3C6");
  private static final Color SHOP_TEXT = Color.web("#2E7D5B");
  private static final Color PARCEL = Color.web("#C68B4E");
  /** How big a parcel is drawn, in m, as in the 3D view. */
  private static final double PARCEL_SIZE = 1.1;
  private static final Color SHADOW = Color.rgb(0, 0, 0, 0.35);
  private static final Color WIND = Color.web("#F4F4F4");
  /** The radius of the wind arrow's dial, in pixels. */
  private static final double WIND_DIAL = 11;
  /** Pixels the arrow's dashes flow per m/s of wind per simulated second. */
  private static final double WIND_FLOW = 6;
  /** Where the wind dial starts in the header, in pixels from the plot's left edge. */
  private static final double WIND_AFTER_TITLE = 110;

  private final Projection projection;
  private final DroneSelection selection;
  private final DronePalette palette;
  private final Canvas canvas = new Canvas();
  private final Map<String, Deque<Vector3D>> trails = new LinkedHashMap<>();
  private Bounds2D seen;
  private WorldSnapshot latest;
  private Mapper shown;
  private Consumer<Vector3D> onSend = point -> { };

  /**
   * Creates a 2D view.
   *
   * @param projection which way it looks
   * @param selection the drone picked in the window, drawn with a ring
   * @param palette gives each drone its colour
   */
  public PlanView(Projection projection, DroneSelection selection, DronePalette palette) {
    this.projection = projection;
    this.selection = selection;
    this.palette = palette;
    getChildren().add(canvas);
    canvas.widthProperty().bind(widthProperty());
    canvas.heightProperty().bind(heightProperty());
    canvas.widthProperty().addListener(o -> paint());
    canvas.heightProperty().addListener(o -> paint());
    // a hidden view is not painted; it catches up as soon as it is shown again
    sceneProperty().addListener((o, was, now) -> paint());
    setMinSize(200, 150);
    canvas.setOnMouseMoved(e -> setCursor(droneAt(e.getX(), e.getY()) != null
        ? Cursor.HAND : Cursor.CROSSHAIR));
    canvas.setOnMouseClicked(e -> {
      if (e.getButton() != MouseButton.PRIMARY || shown == null) {
        return;
      }
      String id = droneAt(e.getX(), e.getY());
      if (id != null) {
        selection.set(id);
      } else if (e.getClickCount() == 2) {
        Vector3D point = pointAt(e.getX(), e.getY());
        if (point != null) {
          onSend.accept(point);
        }
      }
    });
  }

  /**
   * Sets what happens when the view is double-clicked away from a drone: the point there is
   * given to the selected drone. The top view keeps the drone's height and the side view its y.
   *
   * @param action gets the point, in metres
   */
  public void setOnSend(Consumer<Vector3D> action) {
    onSend = action;
  }

  private String droneAt(double x, double y) {
    if (shown == null || latest == null) {
      return null;
    }
    String best = null;
    double bestDistance = PICK_RADIUS;
    for (DroneSnapshot d : latest.drones()) {
      double distance = Math.hypot(shown.toX(projection.h(d.position())) - x,
          shown.toY(projection.v(d.position())) - y);
      if (distance < bestDistance) {
        bestDistance = distance;
        best = d.id();
      }
    }
    return best;
  }

  /** The world point under a pixel, filling the missing axis from the selected drone. */
  private Vector3D pointAt(double x, double y) {
    DroneSnapshot d = latest.drones().stream().filter(b -> b.id().equals(selection.get()))
        .findFirst().orElse(null);
    double h = shown.toH(x);
    double v = shown.toV(y);
    if (projection == Projection.TOP) {
      double height = d != null && d.position().z() >= 2 ? d.position().z() : 15;
      return new Vector3D(h, v, height);
    }
    return new Vector3D(h, d != null ? d.position().y() : 0, Math.max(2, v));
  }

  /**
   * Shows a new snapshot: extends the trails and the fitted area, then repaints.
   *
   * @param snapshot the latest snapshot
   */
  public void update(WorldSnapshot snapshot) {
    boolean reset = latest != null && snapshot.time() < latest.time();
    boolean advanced = latest == null || reset || snapshot.time() > latest.time();
    if (reset) {
      trails.clear();
      seen = null;
    }
    trails.keySet().removeIf(id -> snapshot.drones().stream().noneMatch(d -> d.id().equals(id)));
    if (latest == null || reset) {
      // the ground round the pads, so an empty world still has room to place a drone
      include(new Vector3D(-EMPTY_AREA, -EMPTY_AREA, 0));
      include(new Vector3D(EMPTY_AREA, EMPTY_AREA, EMPTY_AREA));
      for (Obstacle o : snapshot.obstacles()) {
        double[] box = bounds(o);
        include(new Vector3D(box[0], box[1], box[2]));
        include(new Vector3D(box[3], box[4], box[5]));
      }
      for (NoFlyZone zone : snapshot.zones()) {
        include(new Vector3D(zone.centreX() - zone.radius(), zone.centreY() - zone.radius(), 0));
        include(new Vector3D(zone.centreX() + zone.radius(), zone.centreY() + zone.radius(),
            zone.ceiling()));
      }
    }
    latest = snapshot;
    for (DroneSnapshot drone : snapshot.drones()) {
      Deque<Vector3D> trail = trails.computeIfAbsent(drone.id(), id -> new ArrayDeque<>());
      if (advanced) {
        trail.addLast(drone.position());
        if (trail.size() > TRAIL_LENGTH) {
          trail.removeFirst();
        }
      }
      include(drone.position());
    }
    if (getScene() != null) {
      paint(); // the trails and fit keep up while hidden, but only a shown view is painted
    }
  }

  private void include(Vector3D p) {
    double h = projection.h(p);
    double v = projection.v(p);
    seen = seen == null ? Bounds2D.around(h, v) : seen.include(h, v);
    if (projection == Projection.SIDE) {
      seen = seen.include(h, 0);
    }
  }

  private static double[] bounds(Obstacle o) {
    if (o instanceof Building b) {
      return new double[] {b.min().x(), b.min().y(), b.min().z(), b.max().x(), b.max().y(),
          b.max().z()};
    }
    if (o instanceof BoxObstacle b) {
      return new double[] {b.getMin().x(), b.getMin().y(), b.getMin().z(), b.getMax().x(),
          b.getMax().y(), b.getMax().z()};
    }
    if (o instanceof SphereObstacle s) {
      Vector3D c = s.getCenter();
      double r = s.getRadius();
      return new double[] {c.x() - r, c.y() - r, c.z() - r, c.x() + r, c.y() + r, c.z() + r};
    }
    return new double[] {0, 0, 0, 0, 0, 0};
  }

  private void paint() {
    GraphicsContext g = canvas.getGraphicsContext2D();
    double w = canvas.getWidth();
    double h = canvas.getHeight();
    g.setFill(Color.web("#0E0F18"));
    g.fillRect(0, 0, w, h);
    double plotW = w - LEFT - RIGHT;
    double plotH = h - TOP - BOTTOM;
    g.setFill(Color.web("#FFCD75"));
    g.setFont(PixelFonts.heading(12));
    g.fillText(projection.title, LEFT, 22);
    if (seen == null || latest == null || plotW <= 0 || plotH <= 0) {
      return;
    }
    Bounds2D fit = seen.padded(MIN_SPAN, PADDING);
    if (projection == Projection.SIDE) {
      fit = fit.withFloor(-MIN_SPAN * PADDING);
    }
    double scale = Math.min(plotW / (fit.maxH() - fit.minH()),
        plotH / (fit.maxV() - fit.minV()));
    Mapper m = new Mapper(LEFT + plotW / 2.0, TOP + plotH / 2.0,
        (fit.minH() + fit.maxH()) / 2, (fit.minV() + fit.maxV()) / 2, scale);
    shown = m;
    double minH = m.toH(LEFT);
    double maxH = m.toH(LEFT + plotW);
    double minV = m.toV(TOP + plotH);
    double maxV = m.toV(TOP);

    g.setFill(BACKGROUND);
    g.fillRect(LEFT, TOP, plotW, plotH);
    g.save();
    g.beginPath();
    g.rect(LEFT, TOP, plotW, plotH);
    g.clip();
    if (projection == Projection.SIDE) {
      double groundY = m.toY(0);
      g.setFill(GROUND);
      g.fillRect(LEFT, groundY, plotW, TOP + plotH - groundY);
    }
    double step = Bounds2D.niceStep(Math.max(maxH - minH, maxV - minV), 10);
    g.setStroke(GRID);
    g.setLineWidth(1);
    for (double v = Math.ceil(minH / step) * step; v <= maxH; v += step) {
      double x = Math.round(m.toX(v)) + 0.5;
      g.strokeLine(x, TOP, x, TOP + plotH);
    }
    for (double v = Math.ceil(minV / step) * step; v <= maxV; v += step) {
      double y = Math.round(m.toY(v)) + 0.5;
      g.strokeLine(LEFT, y, LEFT + plotW, y);
    }
    paintZones(g, m);
    paintObstacles(g, m);
    paintParcels(g, m);
    if (projection == Projection.SIDE) {
      g.setStroke(GROUND_LINE);
      g.setLineWidth(2);
      g.strokeLine(LEFT, m.toY(0), LEFT + plotW, m.toY(0));
    }
    paintTrails(g, m);
    paintDrones(g, m);
    g.restore();

    g.setFill(AXIS_TEXT);
    g.setFont(PixelFonts.body(16));
    for (double v = Math.ceil(minH / step) * step; v <= maxH; v += step) {
      g.fillText(format(v), m.toX(v) - 8, TOP + plotH + 16);
    }
    for (double v = Math.ceil(minV / step) * step; v <= maxV; v += step) {
      g.fillText(format(v), 8, m.toY(v) + 4);
    }
    g.setStroke(GRID.brighter());
    g.setLineWidth(1);
    g.strokeRect(LEFT + 0.5, TOP + 0.5, plotW, plotH);
    g.setFont(PixelFonts.body(17));
    g.fillText(projection.hLabel, LEFT + plotW - 40, TOP + plotH + 34);
    g.fillText(projection.vLabel, 6, TOP - 8);
    paintWind(g, LEFT + WIND_AFTER_TITLE, latest.wind(), latest.time());
  }

  /**
   * Paints the wind in the header: a dial whose arrow points where the air moves in this view,
   * with dashes that flow along it as fast as the wind blows, and the wind in words.
   */
  private void paintWind(GraphicsContext g, double x, Vector3D wind, double time) {
    double cx = x + WIND_DIAL;
    double cy = 17;
    g.setStroke(GRID.brighter());
    g.setLineWidth(1);
    g.strokeOval(cx - WIND_DIAL, cy - WIND_DIAL, 2 * WIND_DIAL, 2 * WIND_DIAL);
    g.setFill(WIND);
    g.setFont(PixelFonts.body(17));
    g.fillText(WindLabel.describe(wind), x + 2 * WIND_DIAL + 8, 22);
    double h = projection.h(wind);
    double v = projection.v(wind);
    double speed = Math.hypot(h, v);
    if (speed < WindLabel.CALM_SPEED) {
      return;
    }
    // screen y grows downwards
    double dx = h / speed;
    double dy = -v / speed;
    double r = WIND_DIAL - 2;
    double tipX = cx + dx * r;
    double tipY = cy + dy * r;
    g.save();
    g.setStroke(WIND);
    g.setLineWidth(2);
    g.setLineCap(StrokeLineCap.BUTT);
    g.setLineDashes(4, 3);
    g.setLineDashOffset(-(time * speed * WIND_FLOW) % 7);
    g.strokeLine(cx - dx * r, cy - dy * r, tipX, tipY);
    g.restore();
    double head = 5;
    g.setFill(WIND);
    g.fillPolygon(
        new double[] {tipX + dx * 2, tipX - dx * head - dy * head * 0.6,
            tipX - dx * head + dy * head * 0.6},
        new double[] {tipY + dy * 2, tipY - dy * head + dx * head * 0.6,
            tipY - dy * head - dx * head * 0.6}, 3);
  }

  /**
   * Paints each no-fly zone under the buildings and drones: a circle seen from above, and from
   * the side a band from the ground up to its ceiling, with its name.
   */
  private void paintZones(GraphicsContext g, Mapper m) {
    for (NoFlyZone zone : latest.zones()) {
      Vector3D min = new Vector3D(zone.centreX() - zone.radius(), zone.centreY() - zone.radius(),
          0);
      Vector3D max = new Vector3D(zone.centreX() + zone.radius(), zone.centreY() + zone.radius(),
          zone.ceiling());
      double[] r = rect(m, projection.h(min), projection.v(min), projection.h(max),
          projection.v(max));
      g.setFill(ZONE_FILL);
      g.setStroke(ZONE_EDGE);
      g.setLineWidth(2);
      g.setLineDashes(6, 4);
      if (projection == Projection.TOP) {
        g.fillOval(r[0], r[1], r[2], r[3]);
        g.strokeOval(r[0], r[1], r[2], r[3]);
      } else {
        g.fillRect(r[0], r[1], r[2], r[3]);
        g.strokeRect(r[0], r[1], r[2], r[3]);
      }
      g.setLineDashes();
      g.setFill(ZONE_EDGE);
      g.setFont(PixelFonts.heading(10));
      g.fillText("NO FLY · " + zone.id().toUpperCase(Locale.ROOT), r[0] + 4, r[1] + 14);
    }
  }

  private void paintObstacles(GraphicsContext g, Mapper m) {
    g.setLineWidth(1);
    for (Obstacle o : latest.obstacles()) {
      if (o instanceof Building b && b.style() == Building.Style.HOUSE) {
        paintHouse(g, m, b);
        continue;
      }
      if (o instanceof Building b && b.style() == Building.Style.SHOP) {
        paintShop(g, m, b);
        continue;
      }
      double[] box = bounds(o);
      Vector3D min = new Vector3D(box[0], box[1], box[2]);
      Vector3D max = new Vector3D(box[3], box[4], box[5]);
      double[] r = rect(m, projection.h(min), projection.v(min), projection.h(max),
          projection.v(max));
      g.setFill(BUILDING);
      g.setStroke(BUILDING.brighter());
      if (o instanceof SphereObstacle) {
        g.fillOval(r[0], r[1], r[2], r[3]);
        g.strokeOval(r[0], r[1], r[2], r[3]);
      } else {
        g.fillRect(r[0], r[1], r[2], r[3]);
        g.strokeRect(r[0], r[1], r[2], r[3]);
      }
    }
  }

  /** A shop: cream, with SHOP written on it. */
  private void paintShop(GraphicsContext g, Mapper m, Building o) {
    Vector3D min = o.min();
    Vector3D max = o.max();
    double[] r = rect(m, projection.h(min), projection.v(min), projection.h(max),
        projection.v(max));
    g.setFill(SHOP_WALL);
    g.fillRect(r[0], r[1], r[2], r[3]);
    g.setStroke(SHOP_TEXT);
    g.strokeRect(r[0], r[1], r[2], r[3]);
    g.setFill(SHOP_TEXT);
    g.setFont(PixelFonts.heading(9));
    g.fillText("SHOP", r[0] + 2, r[1] + r[3] / 2 + 4);
  }

  /** The parcels on the ground where drones dropped them, as small boxes. */
  private void paintParcels(GraphicsContext g, Mapper m) {
    g.setFill(PARCEL);
    g.setStroke(PARCEL.darker());
    g.setLineWidth(1);
    double half = PARCEL_SIZE / 2;
    for (Vector3D spot : latest.parcels()) {
      double[] r = projection == Projection.TOP
          ? rect(m, spot.x() - half, spot.y() - half, spot.x() + half, spot.y() + half)
          : rect(m, spot.x() - half, 0, spot.x() + half, PARCEL_SIZE * 0.75);
      // at least a few pixels, so it shows when zoomed out
      double w = Math.max(5, r[2]);
      double h = Math.max(5, r[3]);
      g.fillRect(r[0] + r[2] / 2 - w / 2, r[1] + r[3] - h, w, h);
      g.strokeRect(r[0] + r[2] / 2 - w / 2, r[1] + r[3] - h, w, h);
    }
  }

  private void paintHouse(GraphicsContext g, Mapper m, Building o) {
    Vector3D min = o.min();
    Vector3D max = o.max();
    boolean ridgeAlongX = max.x() - min.x() >= max.y() - min.y();
    double cx = (min.x() + max.x()) / 2;
    if (projection == Projection.TOP) {
      double[] roof = rect(m, min.x(), min.y(), max.x(), max.y());
      g.setFill(HOUSE_ROOF);
      g.fillRect(roof[0], roof[1], roof[2], roof[3]);
      g.setStroke(HOUSE_ROOF.darker());
      g.strokeRect(roof[0], roof[1], roof[2], roof[3]);
      double cy = (min.y() + max.y()) / 2;
      if (ridgeAlongX) {
        g.strokeLine(m.toX(min.x()), m.toY(cy), m.toX(max.x()), m.toY(cy));
      } else {
        g.strokeLine(m.toX(cx), m.toY(min.y()), m.toX(cx), m.toY(max.y()));
      }
      return;
    }
    double eaves = o.eavesHeight();
    double[] walls = rect(m, min.x(), 0, max.x(), eaves);
    g.setFill(HOUSE_WALL);
    g.fillRect(walls[0], walls[1], walls[2], walls[3]);
    g.setStroke(HOUSE_WALL.darker());
    g.strokeRect(walls[0], walls[1], walls[2], walls[3]);
    g.setFill(HOUSE_ROOF);
    g.setStroke(HOUSE_ROOF.darker());
    if (ridgeAlongX) {
      double[] roof = rect(m, min.x(), eaves, max.x(), max.z());
      g.fillRect(roof[0], roof[1], roof[2], roof[3]);
      g.strokeRect(roof[0], roof[1], roof[2], roof[3]);
    } else {
      double[] xs = {m.toX(min.x()), m.toX(max.x()), m.toX(cx)};
      double[] ys = {m.toY(eaves), m.toY(eaves), m.toY(max.z())};
      g.fillPolygon(xs, ys, 3);
      g.strokePolygon(xs, ys, 3);
    }
  }

  private void paintTrails(GraphicsContext g, Mapper m) {
    g.setLineWidth(2);
    g.setLineCap(StrokeLineCap.SQUARE);
    g.setLineJoin(StrokeLineJoin.ROUND);
    for (Map.Entry<String, Deque<Vector3D>> entry : trails.entrySet()) {
      Iterator<Vector3D> it = entry.getValue().iterator();
      if (!it.hasNext()) {
        continue;
      }
      g.beginPath();
      Vector3D first = it.next();
      g.moveTo(m.toX(projection.h(first)), m.toY(projection.v(first)));
      while (it.hasNext()) {
        Vector3D p = it.next();
        g.lineTo(m.toX(projection.h(p)), m.toY(projection.v(p)));
      }
      g.setStroke(colour(entry.getKey()).deriveColor(0, 1, 1, 0.43));
      g.stroke();
    }
  }

  private void paintDrones(GraphicsContext g, Mapper m) {
    g.setFont(PixelFonts.heading(10));
    for (DroneSnapshot body : latest.drones()) {
      double x = m.toX(projection.h(body.position()));
      double y = m.toY(projection.v(body.position()));
      if (projection == Projection.SIDE && body.position().z() > 0) {
        g.setFill(SHADOW);
        g.fillRect(x - 7, m.toY(0) - 2, 14, 4);
      }
      Color c = colour(body.id());
      // drones are square markers with a hard dark outline, for the pixel look
      g.setFill(Color.web("#0E0F18"));
      g.fillRect(x - 8, y - 8, 16, 16);
      g.setFill(c);
      g.fillRect(x - 6, y - 6, 12, 12);
      if (body.id().equals(selection.get())) {
        g.setStroke(c);
        g.setLineWidth(3);
        g.strokeRect(x - 12, y - 12, 24, 24);
      }
      g.setFill(c.brighter());
      g.fillText(body.id(), x + 10, y - 8);
    }
  }

  private Color colour(String droneId) {
    int rgb = palette.colourOf(droneId);
    return Color.rgb((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
  }

  private static double[] rect(Mapper m, double h1, double v1, double h2, double v2) {
    double x1 = m.toX(h1);
    double x2 = m.toX(h2);
    double y1 = m.toY(v1);
    double y2 = m.toY(v2);
    return new double[] {Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1),
        Math.abs(y2 - y1)};
  }

  private static String format(double value) {
    double rounded = Math.abs(value) < 1e-9 ? 0 : value;
    return rounded == Math.rint(rounded) ? String.valueOf((long) rounded)
        : String.format(Locale.ROOT, "%.1f", rounded);
  }

  private record Mapper(double centreX, double centreY, double midH, double midV,
      double scale) {

    double toX(double h) {
      return centreX + (h - midH) * scale;
    }

    double toY(double v) {
      return centreY - (v - midV) * scale;
    }

    double toH(double x) {
      return midH + (x - centreX) / scale;
    }

    double toV(double y) {
      return midV - (y - centreY) / scale;
    }
  }
}
