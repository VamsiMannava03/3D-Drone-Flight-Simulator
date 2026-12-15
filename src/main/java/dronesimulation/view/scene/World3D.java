package dronesimulation.view.scene;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.world.NoFlyZone;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DronePhase;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.WindEffect;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javafx.animation.AnimationTimer;
import javafx.css.PseudoClass;
import javafx.geometry.Point3D;
import javafx.scene.AmbientLight;
import javafx.scene.DirectionalLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SnapshotParameters;
import javafx.scene.SubScene;
import javafx.scene.control.Label;
import javafx.scene.Cursor;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.shape.VertexFormat;
import javafx.scene.transform.Affine;

/**
 * The 3D view: the landscape and town, and every drone with its trail and
 * target, seen through an orbit camera. Drag to turn the camera, drag with the right button
 * to move it, and scroll to zoom. Click a drone to select it, double-click it to follow it, and
 * double-click the ground to send the selected drone there. With follow on, the camera keeps the selected drone in the
 * middle.
 *
 * <p>The view only reads snapshots; the model is z-up, so the whole world hangs under one
 * group that turns it into JavaFX's y-down coordinates.
 *
 * <p>The world is built from blocks, like a cartoon block game. By default it is drawn at full
 * resolution with smoothed edges, so every detail is clear. {@link #setPixelated(boolean)}
 * switches to a retro look: drawn at half the resolution and shown enlarged without
 * smoothing, so every pixel is a crisp {@value #PIXEL} by {@value #PIXEL} square, under a
 * dithered sky. Drone labels stay sharp on top in both.
 *
 * <p>Gusts drawn like a wind icon, lines that end in a curl with dashes beside them, drift with the wind of the snapshot, so its direction, speed and gusts
 * can be seen; they move with simulated time.
 */
public final class World3D extends StackPane {

  /** The vertical field of view in degrees. */
  static final double FIELD_OF_VIEW = 50;

  private static final double[] OVERVIEW_TARGET = {20, 0, 10};
  private static final double OVERVIEW_DISTANCE = 125;
  /** The size of one big pixel, in screen pixels, while pixelated. */
  static final int PIXEL = 2;

  private static final double[] SUN = {0.55, -0.42, 0.72};
  private static final int DARK = 0x24272C;
  private static final int ROTOR = 0x15171A;
  private static final int THRUST = 0xFFDB40;
  /** The colour of the arrow showing the wind that meets the selected drone. */
  private static final int WIND_ARROW = 0xC4B5FD;
  private static final int PAD_COLOUR = 0x333C57;
  private static final Color SHADOW = Color.rgb(0x1A, 0x1C, 0x2C);
  private static final int RING_SEGMENTS = 8;

  /** Line width in metres per metre of camera distance, so lines look the same when zooming. */
  private static final double LINE_WIDTH_PER_METRE = 0.0045;
  private static final double MIN_LINE_WIDTH = 0.18;
  private static final double PAD_RADIUS = 1.8;
  private static final double SELECTION_RING_RADIUS = 2.2;
  private static final PseudoClass ALERT = PseudoClass.getPseudoClass("alert");
  /** How fast the ring round a drone low on battery pulses, in radians a second. */
  private static final double PULSE_RATE = 7;
  /** How long a dash of the line home is, in m. */
  private static final double HOME_DASH = 1.5;
  /** How long the ripple where a parcel lands spreads for, in simulated seconds. */
  private static final double RIPPLE_SECONDS = 1.8;
  /** How far the ripple where a parcel lands spreads, in m. */
  private static final double RIPPLE_RADIUS = 6;
  /** The trail's width at the drone, as a multiple of the line width. */
  private static final double TRAIL_PER_WIDTH = 1.8;
  /** How opaque the lines (pad rings, thrust, selection) are. */
  private static final double LINE_OPACITY = 0.9;
  /** The colour of no-fly zones. */
  private static final int ZONE_COLOUR = 0xD81E3C;
  /** How opaque a no-fly zone's walls are: enough to see, little enough to see through. */
  private static final double ZONE_OPACITY = 0.38;
  /** The width of the bands round a no-fly zone, in m. */
  private static final double ZONE_BAND_WIDTH = 0.35;
  /** How opaque the trails and target beacons are, so they never hide a drone. */
  private static final double MARK_OPACITY = 0.45;
  /** The colour of the wind streaks. */
  private static final int WIND_COLOUR = 0xE8F4FF;
  /** How opaque the wind streaks are: enough to see, faint enough not to hide the drones. */
  private static final double WIND_OPACITY = 0.78;
  /** The streaks' width, as a multiple of the line width. */
  private static final double WIND_PER_WIDTH = 1.3;
  /** Metres of thrust arrow per newton of thrust. */
  private static final double THRUST_ARROW_SCALE = 0.12;
  /** The wind arrow's length per m/s of wind, in m. */
  private static final double WIND_ARROW_PER_MS = 0.6;
  /** The gap between the wind arrow's tip and the drone, in m. */
  private static final double WIND_ARROW_GAP = 2;
  private static final double LABEL_LIFT = 1.6;
  private static final double FOLLOW_DISTANCE = 40;
  /** How quickly the camera catches up with a followed drone, per s: soft, like a crane. */
  private static final double FOLLOW_RATE = 3;
  /** The height angle the camera glides to when it starts following, in radians. */
  private static final double FOLLOW_PITCH = Math.toRadians(24);
  /** The distance the camera glides to when it turns to an event, in m. */
  private static final double FOCUS_DISTANCE = 70;
  /** How long after the user moves the camera an event leaves it alone, in s. */
  private static final double HANDS_OFF = 6;
  private static final double MAX_FRAME_SECONDS = 0.1;
  /** How near a click must be to a drone, in pixels, to pick it. */
  private static final double PICK_RADIUS = 28;
  private static final double SEND_MIN_HEIGHT = 2;
  private static final double SEND_DEFAULT_HEIGHT = 15;

  private static final float[] QUAD_FRAME = DroneModels.quadFrame().toArray();
  private static final float[] QUAD_BODY = DroneModels.quadBody().toArray();
  private static final float[] HEX_FRAME = DroneModels.hexFrame().toArray();
  private static final float[] HEX_BODY = DroneModels.hexBody().toArray();
  private static final float[] ROTOR_BLADES = DroneModels.rotorBlades().toArray();
  private static final float[] PLANE_BODY = DroneModels.planeBody().toArray();
  private static final float[] PLANE_DETAILS = DroneModels.planeDetails().toArray();
  private static final float[] PROPELLER = DroneModels.propeller().toArray();
  /** A square slab two units wide, standing on the ground. */
  private static final float[] PAD =
      new MeshBuilder().box(Mat4.translation(0, 0, 0.05), 2, 2, 0.1).toArray();
  /** A flat square two units wide, for shadows. */
  private static final float[] SQUARE =
      new MeshBuilder().plane(Mat4.identity(), 2, 2).toArray();

  private final DroneSelection selection;
  private final DronePalette palette;
  private final Group world = new Group();
  private final Group town = new Group();
  private final Group drones = new Group();
  private final Group lines = new Group();
  private final Group zones = new Group();
  private final Group parcels = new Group();
  private final Map<Integer, TriangleMesh> parcelMeshes = new HashMap<>();
  private final Pane labels = new Pane();
  private final PerspectiveCamera camera = new PerspectiveCamera(true);
  private final Affine cameraPlace = new Affine();
  private final OrbitCamera orbit = new OrbitCamera(OVERVIEW_TARGET, -2.3, 0.5,
      OVERVIEW_DISTANCE);
  private final Map<String, DroneNode> nodes = new HashMap<>();
  private final Map<String, Label> labelsById = new HashMap<>();
  private final Map<Integer, TriangleMesh> lineMeshes = new HashMap<>();
  private final Map<Integer, TriangleMesh> markMeshes = new HashMap<>();
  private final WindStreaks wind = new WindStreaks(OVERVIEW_TARGET, 7);
  private final TriangleMesh windMesh = new TriangleMesh(VertexFormat.POINT_NORMAL_TEXCOORD);
  private final SubScene subScene;
  private final ImageView screen = new ImageView();
  private final SnapshotParameters snapshotParameters = new SnapshotParameters();
  private WritableImage frameImage;
  private final ImageView sky = new ImageView();
  private WritableImage skyImage;
  private int skyHorizon = Integer.MIN_VALUE;
  private boolean pixelated;
  private boolean skyPixelated;
  private final AnimationTimer timer;
  private List<Obstacle> builtFor;
  private List<NoFlyZone> zonesBuiltFor;
  private WorldSnapshot latest;
  private double lastTime = -1;
  /** Real seconds since the view opened, for pulsing marks that pulse even when paused. */
  private double pulseClock;
  private boolean following;
  private boolean glideIn;
  private double movedByHandAt = Double.NEGATIVE_INFINITY;
  private double dragX;
  private double dragY;
  private long lastFrame;
  private Consumer<Vector3D> onSend = point -> { };
  private Consumer<String> onFollow = id -> { };
  private Runnable onStopFollowing = () -> { };

  /**
   * Creates the 3D view.
   *
   * @param selection the drone picked in the window, followed by the camera
   * @param palette gives each drone its colour
   */
  public World3D(DroneSelection selection, DronePalette palette) {
    this.selection = Objects.requireNonNull(selection, "selection");
    this.palette = Objects.requireNonNull(palette, "palette");
    world.getTransforms().add(new Affine(1, 0, 0, 0, 0, 0, -1, 0, 0, 1, 0, 0));
    // the see-through zones last, so what is behind them is already drawn
    MeshView windView = new MeshView(windMesh);
    windView.setMaterial(FxMeshes.glow(FxMeshes.rgb(WIND_COLOUR, WIND_OPACITY)));
    windView.setCullFace(CullFace.NONE);
    windView.setMouseTransparent(true);
    world.getChildren().addAll(landscape(), town, drones, parcels, lines, windView, zones,
        lights(), camera);
    camera.setFieldOfView(FIELD_OF_VIEW);
    camera.setNearClip(0.3);
    camera.setFarClip(9000);
    camera.getTransforms().add(cameraPlace);
    // smoothed edges for the clear look; the big pixels hide them anyway
    subScene = new SubScene(world, 800, 600, true, SceneAntialiasing.BALANCED);
    // see-through, so the pixel sky behind it shows; a gradient fill here would break the 3D
    // depth test in JavaFX, which is why the sky is a separate image
    subScene.setFill(Color.TRANSPARENT);
    subScene.setCamera(camera);
    snapshotParameters.setFill(Color.TRANSPARENT);
    sky.setManaged(false);
    screen.setSmooth(false);
    screen.setManaged(false);
    // the small scene must stay in the window to be drawn; the big pixels cover it
    subScene.setManaged(false);
    labels.setMouseTransparent(true);
    // the small scene first, so the sky covers it; the big pixels go on top of the sky
    getChildren().addAll(subScene, sky, screen, labels);
    // the clear look first: the sky behind the full-size scene, no big pixels
    screen.setVisible(false);
    sky.toBack();
    subScene.widthProperty().bind(widthProperty());
    subScene.heightProperty().bind(heightProperty());
    setMinSize(200, 150);
    Rectangle clip = new Rectangle();
    clip.widthProperty().bind(widthProperty());
    clip.heightProperty().bind(heightProperty());
    setClip(clip);
    installMouse();
    placeCamera();
    timer = new AnimationTimer() {
      @Override
      public void handle(long now) {
        double dt = lastFrame == 0 ? 1.0 / 60
            : Math.min(MAX_FRAME_SECONDS, (now - lastFrame) / 1e9);
        lastFrame = now;
        frame(dt);
      }
    };
    timer.start();
  }

  /**
   * Shows a new snapshot from the next frame on.
   *
   * @param snapshot the latest snapshot
   */
  public void update(WorldSnapshot snapshot) {
    latest = snapshot;
  }

  /**
   * Turns following the selected drone on or off.
   *
   * @param follow true to keep the selected drone in the middle
   */
  public void setFollowing(boolean follow) {
    glideIn = follow && !following;
    following = follow;
  }

  /**
   * Swings the camera smoothly to a drone, for a moment that matters, unless it already follows
   * a drone or the user moved it by hand in the last few seconds.
   *
   * @param droneId the drone to look at
   */
  public void focusOn(String droneId) {
    if (following || latest == null || pulseClock - movedByHandAt < HANDS_OFF) {
      return;
    }
    latest.drones().stream().filter(d -> d.id().equals(droneId)).findFirst().ifPresent(d ->
        orbit.glideTo(DroneMotion.visualCentre(d), Math.min(orbit.getDistance(), FOCUS_DISTANCE),
            Double.NaN));
  }

  /**
   * Tells whether the camera follows the selected drone.
   *
   * @return true when following
   */
  public boolean isFollowing() {
    return following;
  }

  /**
   * Sets what happens when the view stops following the drone by itself, because the user
   * moved the camera, so a follow switch can be turned off too.
   *
   * @param action run when following stops
   */
  public void setOnStopFollowing(Runnable action) {
    onStopFollowing = Objects.requireNonNull(action, "action");
  }

  /** Glides the camera back over the whole town. */
  public void overview() {
    following = false;
    orbit.glideTo(OVERVIEW_TARGET, OVERVIEW_DISTANCE, Double.NaN);
  }

  /**
   * Turns the pixel look on or off: drawn at a third of the resolution and enlarged with hard
   * edges, or drawn at full resolution.
   *
   * @param on true for big pixels
   */
  public void setPixelated(boolean on) {
    if (on == pixelated) {
      return;
    }
    pixelated = on;
    if (on) {
      subScene.widthProperty().unbind();
      subScene.heightProperty().unbind();
      subScene.toBack();
      screen.setVisible(true);
    } else {
      screen.setVisible(false);
      sky.toBack();
      subScene.relocate(0, 0);
      subScene.widthProperty().bind(widthProperty());
      subScene.heightProperty().bind(heightProperty());
    }
  }

  /**
   * Tells whether the view is drawn with big pixels.
   *
   * @return true when pixelated
   */
  public boolean isPixelated() {
    return pixelated;
  }

  /**
   * Draws the 3D scene at low resolution into an image and shows it enlarged, pixel for pixel,
   * filling the view from its top left corner.
   */
  private void renderPixelated() {
    int w = Math.max(1, (int) Math.ceil(getWidth() / PIXEL));
    int h = Math.max(1, (int) Math.ceil(getHeight() / PIXEL));
    if (subScene.getWidth() != w || subScene.getHeight() != h) {
      subScene.setWidth(w);
      subScene.setHeight(h);
    }
    if (frameImage == null || frameImage.getWidth() != w || frameImage.getHeight() != h) {
      frameImage = new WritableImage(w, h);
    }
    subScene.relocate(0, 0);
    subScene.snapshot(snapshotParameters, frameImage);
    screen.setImage(frameImage);
    screen.relocate(0, 0);
    screen.setFitWidth(w * PIXEL);
    screen.setFitHeight(h * PIXEL);
  }

  /**
   * Paints the sky behind the scene with its horizon where the camera sees it: dithered in big
   * pixels for the retro look, or as one smooth column stretched across the view. It is painted
   * again only when the look, the view's size or the horizon's row changes.
   */
  private void drawSky() {
    int scale = pixelated ? PIXEL : 1;
    int w = pixelated ? Math.max(1, (int) Math.ceil(getWidth() / PIXEL)) : 1;
    int h = Math.max(1, (int) Math.ceil(getHeight() / scale));
    int horizon = (int) Math.round(horizonRow(h));
    boolean resized = skyImage == null || skyImage.getWidth() != w
        || skyImage.getHeight() != h;
    if (resized || horizon != skyHorizon || pixelated != skyPixelated) {
      if (resized) {
        skyImage = new WritableImage(w, h);
        sky.setImage(skyImage);
      }
      int[] pixels = pixelated ? PixelSky.paint(w, h, horizon) : PixelSky.smooth(h, horizon);
      skyImage.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(),
          pixels, 0, w);
      skyHorizon = horizon;
      skyPixelated = pixelated;
    }
    sky.setSmooth(!pixelated);
    sky.relocate(0, 0);
    sky.setFitWidth(pixelated ? w * PIXEL : getWidth());
    sky.setFitHeight(h * scale);
  }

  /** The row of the horizon in an image this high: where a far level point appears. */
  private double horizonRow(int h) {
    double[] eye = orbit.eye();
    double[] target = orbit.target();
    double dx = target[0] - eye[0];
    double dy = target[1] - eye[1];
    double len = Math.max(1e-9, Math.hypot(dx, dy));
    double far = 1e5;
    double[] point = {eye[0] + dx / len * far, eye[1] + dy / len * far, eye[2]};
    double[] p = new CameraFrame(eye, target).project(point, FIELD_OF_VIEW, h, h);
    return p == null ? -h : p[1];
  }

  /** The width the scene is drawn at on screen, in pixels: whole big pixels when pixelated. */
  private double viewWidth() {
    return pixelated ? Math.max(1, Math.ceil(getWidth() / PIXEL)) * PIXEL : getWidth();
  }

  /** The height the scene is drawn at on screen, in pixels. */
  private double viewHeight() {
    return pixelated ? Math.max(1, Math.ceil(getHeight() / PIXEL)) * PIXEL : getHeight();
  }

  /** Stops the frame timer, when the window closes. */
  public void stop() {
    timer.stop();
  }

  private static Group landscape() {
    Group land = new Group();
    land.getChildren().addAll(FxMeshes.views(TownBuilder.landscape()));
    MeshView water = FxMeshes.view(TownBuilder.water().toArray(),
        FxMeshes.rgb(TownBuilder.WATER, 0.85));
    land.getChildren().add(water);
    return land;
  }

  private static Group lights() {
    // Bright, flat light, as in a block game: a strong sky light so every colour stays clear,
    // a sun that makes each side of a block a different shade, and a faint bounce light so
    // sides facing away from the sun are not flat.
    AmbientLight ambient = new AmbientLight(Color.color(0.62, 0.62, 0.66));
    DirectionalLight sun = new DirectionalLight(Color.color(0.52, 0.50, 0.44));
    sun.setDirection(new Point3D(-SUN[0], -SUN[1], -SUN[2]));
    DirectionalLight bounce = new DirectionalLight(Color.color(0.10, 0.10, 0.12));
    bounce.setDirection(new Point3D(SUN[0], SUN[1], -0.3));
    return new Group(ambient, sun, bounce);
  }

  /**
   * Sets what happens when the ground is double-clicked: the point there, at the selected
   * drone's height, is given to it.
   *
   * @param action gets the point, in metres
   */
  public void setOnSend(Consumer<Vector3D> action) {
    onSend = Objects.requireNonNull(action, "action");
  }

  /**
   * Sets what happens when a drone is double-clicked.
   *
   * @param action gets the drone's id
   */
  public void setOnFollow(Consumer<String> action) {
    onFollow = Objects.requireNonNull(action, "action");
  }

  /**
   * Finds the drone drawn nearest to a point of the view.
   *
   * @param x the x in pixels
   * @param y the y in pixels
   * @return the drone's id, or {@code null} if none is within {@link #PICK_RADIUS} pixels
   */
  private String droneAt(double x, double y) {
    WorldSnapshot s = latest;
    if (s == null) {
      return null;
    }
    CameraFrame frame = new CameraFrame(orbit.eye(), orbit.target());
    String best = null;
    double bestDistance = PICK_RADIUS;
    for (DroneSnapshot d : s.drones()) {
      double[] at = frame.project(DroneMotion.visualCentre(d), FIELD_OF_VIEW, viewWidth(),
          viewHeight());
      if (at != null && Math.hypot(at[0] - x, at[1] - y) < bestDistance) {
        bestDistance = Math.hypot(at[0] - x, at[1] - y);
        best = d.id();
      }
    }
    return best;
  }

  /** The point under a pixel at the height the selected drone flies at, or null. */
  private Vector3D groundAt(double x, double y) {
    DroneSnapshot d = selected();
    double height = d != null && d.position().z() >= SEND_MIN_HEIGHT
        ? d.position().z() : SEND_DEFAULT_HEIGHT;
    double[] p = new CameraFrame(orbit.eye(), orbit.target()).pointOnPlane(x, y, FIELD_OF_VIEW,
        viewWidth(), viewHeight(), height);
    return p == null ? null : new Vector3D(p[0], p[1], p[2]);
  }

  private void installMouse() {
    setOnMouseMoved(e -> setCursor(
        droneAt(e.getX(), e.getY()) != null ? Cursor.HAND : Cursor.DEFAULT));
    setOnMouseClicked(e -> {
      if (e.getButton() != MouseButton.PRIMARY || !e.isStillSincePress()) {
        return;
      }
      String id = droneAt(e.getX(), e.getY());
      if (id != null) {
        selection.set(id);
        if (e.getClickCount() == 2) {
          onFollow.accept(id);
        }
      } else if (e.getClickCount() == 2) {
        Vector3D point = groundAt(e.getX(), e.getY());
        if (point != null) {
          onSend.accept(point);
        }
      }
    });
    setOnMousePressed(e -> {
      dragX = e.getX();
      dragY = e.getY();
    });
    setOnMouseDragged(e -> {
      double dx = e.getX() - dragX;
      double dy = e.getY() - dragY;
      dragX = e.getX();
      dragY = e.getY();
      movedByHandAt = pulseClock;
      if (e.getButton() == MouseButton.PRIMARY) {
        orbit.orbit(-dx * 0.006, dy * 0.006);
      } else {
        if (following) {
          following = false; // moving the camera by hand lets go of the drone
          onStopFollowing.run();
        }
        orbit.pan(dx, dy);
      }
      placeCamera();
    });
    setOnScroll(e -> {
      movedByHandAt = pulseClock;
      orbit.zoom(e.getDeltaY() / 40);
      placeCamera();
    });
  }

  private void placeCamera() {
    FxMeshes.set(cameraPlace, new CameraFrame(orbit.eye(), orbit.target()).matrix());
  }

  private DroneSnapshot selected() {
    if (latest == null) {
      return null;
    }
    String id = selection.get();
    return latest.drones().stream().filter(d -> d.id().equals(id)).findFirst().orElse(null);
  }

  private void frame(double dt) {
    WorldSnapshot s = latest;
    if (s == null) {
      return;
    }
    if (s.time() < lastTime) {
      removeDrones(Set.of()); // the simulation was reset: fresh trails
    }
    // the air moves with simulated time: still when paused, faster when sped up
    double simulated = lastTime < 0 ? 0 : s.time() - lastTime;
    lastTime = s.time();
    if (!s.obstacles().equals(builtFor)) {
      builtFor = s.obstacles();
      rebuildTown(s.obstacles());
    }
    if (!s.zones().equals(zonesBuiltFor)) {
      zonesBuiltFor = s.zones();
      rebuildZones(s.zones());
    }
    Set<String> present = new HashSet<>();
    s.drones().forEach(d -> present.add(d.id()));
    removeDrones(present);
    for (DroneSnapshot d : s.drones()) {
      DroneNode node = nodes.computeIfAbsent(d.id(), id -> {
        DroneNode n = new DroneNode(d, palette.colourOf(id));
        drones.getChildren().add(n.group);
        return n;
      });
      node.update(d, dt);
    }
    pulseClock += dt;
    DroneSnapshot followed = selected();
    if (following && followed != null) {
      if (glideIn) { // ease in close and low, instead of jumping
        glideIn = false;
        orbit.glideTo(null, Math.min(orbit.getDistance(), FOLLOW_DISTANCE), FOLLOW_PITCH);
      }
      orbit.follow(DroneMotion.leadPoint(followed), dt, FOLLOW_RATE);
    }
    orbit.glide(dt);
    placeCamera();
    drawLines(s);
    drawParcels(s);
    drawWind(s.wind(), simulated, s.time());
    drawLabels(s);
    drawSky();
    if (pixelated) {
      renderPixelated();
    }
  }

  /** Drops the shapes and labels of every drone whose id is not kept. */
  private void removeDrones(Set<String> keep) {
    nodes.entrySet().removeIf(e -> {
      boolean gone = !keep.contains(e.getKey());
      if (gone) {
        drones.getChildren().remove(e.getValue().group);
        labels.getChildren().remove(labelsById.remove(e.getKey()));
      }
      return gone;
    });
  }

  /** Builds the no-fly zones: see-through red columns with bright bands round them. */
  private void rebuildZones(List<NoFlyZone> list) {
    MeshBuilder walls = new MeshBuilder();
    MeshBuilder bands = new MeshBuilder();
    for (NoFlyZone z : list) {
      ZoneShapes.walls(walls, z.centreX(), z.centreY(), z.radius(), z.ceiling());
      ZoneShapes.bands(bands, z.centreX(), z.centreY(), z.radius(), z.ceiling(), ZONE_BAND_WIDTH);
    }
    MeshView wallView = FxMeshes.view(walls.toArray(), FxMeshes.rgb(ZONE_COLOUR, ZONE_OPACITY));
    MeshView bandView = FxMeshes.view(bands.toArray(), FxMeshes.rgb(ZONE_COLOUR));
    bandView.setMaterial(FxMeshes.glow(FxMeshes.rgb(ZONE_COLOUR, 0.85)));
    zones.getChildren().setAll(bandView, wallView);
  }

  private void rebuildTown(List<Obstacle> obstacles) {
    town.getChildren().setAll(FxMeshes.views(TownBuilder.town(obstacles)));
  }

  private void drawLines(WorldSnapshot s) {
    Map<Integer, MeshBuilder> byColour = new HashMap<>();
    Map<Integer, MeshBuilder> marksByColour = new HashMap<>();
    double width = Math.max(MIN_LINE_WIDTH, orbit.getDistance() * LINE_WIDTH_PER_METRE);
    for (DroneSnapshot d : s.drones()) {
      DroneNode node = nodes.get(d.id());
      MeshBuilder own = byColour.computeIfAbsent(node.motion.colour(), c -> new MeshBuilder());
      Lines.ring(own, d.home().x(), d.home().y(), 0.12, PAD_RADIUS * 1.25, RING_SEGMENTS, width);
      MeshBuilder marks = marksByColour.computeIfAbsent(node.motion.colour(),
          c -> new MeshBuilder());
      VoxelMarks.trail(marks, node.motion.trail(), width * TRAIL_PER_WIDTH);
      double[] centre = DroneMotion.visualCentre(d);
      DronePhase phase = DronePhase.of(d, s.events());
      if (phase == DronePhase.LOW_BATTERY || phase == DronePhase.RETURNING_HOME) {
        drawPhase(byColour, d, centre, phase, width);
      }
      if (d.payload() > 0 && !d.crashed()) { // the line the parcel hangs on
        Lines.segment(own, centre, Parcels.hangPoint(d), width * 0.5);
      }
      if (d.target() != null && d.active()) {
        VoxelMarks.beacon(marks, d.target().x(), d.target().y(), d.target().z(), width);
      }
      Vector3D thrust = d.thrust();
      if (thrust.magnitude() > 0.1 && !d.crashed()) {
        Vector3D tip = new Vector3D(centre[0], centre[1], centre[2])
            .add(thrust.scale(THRUST_ARROW_SCALE));
        Lines.segment(byColour.computeIfAbsent(THRUST, c -> new MeshBuilder()), centre,
            new double[] {tip.x(), tip.y(), tip.z()}, width);
      }
      if (d.id().equals(selection.get())) {
        Lines.ring(own, centre[0], centre[1], centre[2], SELECTION_RING_RADIUS, RING_SEGMENTS,
            width);
        drawWindArrow(byColour.computeIfAbsent(WIND_ARROW, c -> new MeshBuilder()), d, centre,
            width);
      }
    }
    drawDropRipples(byColour, s, width);
    show(byColour, lineMeshes, LINE_OPACITY);
    show(marksByColour, markMeshes, MARK_OPACITY);
  }

  /**
   * Draws an arrow blowing at a drone from upwind, as long as the wind there is strong, so the
   * push its lean fights can be seen.
   */
  private static void drawWindArrow(MeshBuilder out, DroneSnapshot d, double[] centre,
      double width) {
    double speed = WindEffect.speed(d);
    if (speed < WindEffect.CALM || d.crashed()) {
      return;
    }
    double dx = d.wind().x() / speed;
    double dy = d.wind().y() / speed;
    double z = centre[2];
    double[] tip = {centre[0] - dx * WIND_ARROW_GAP, centre[1] - dy * WIND_ARROW_GAP, z};
    double length = speed * WIND_ARROW_PER_MS;
    double[] tail = {tip[0] - dx * length, tip[1] - dy * length, z};
    Lines.segment(out, tail, tip, width * 2.5);
    double barb = Math.min(1.5, length * 0.4);
    for (double side : new double[] {-1, 1}) { // the two strokes of the head, swept back 30°
      double c = Math.cos(Math.toRadians(150 * side));
      double s = Math.sin(Math.toRadians(150 * side));
      double[] end = {tip[0] + (dx * c - dy * s) * barb, tip[1] + (dx * s + dy * c) * barb, z};
      Lines.segment(out, tip, end, width * 2.5);
    }
  }

  /** Moves the wind streaks on by the simulated time that passed, and redraws them. */
  private void drawWind(Vector3D air, double simulated, double time) {
    double[] centre = orbit.target();
    wind.advance(air, simulated, centre);
    MeshBuilder streaks = new MeshBuilder();
    double width = Math.max(MIN_LINE_WIDTH, orbit.getDistance() * LINE_WIDTH_PER_METRE);
    wind.draw(streaks, air, time, width * WIND_PER_WIDTH);
    FxMeshes.update(windMesh, streaks.toArray());
  }

  /**
   * Puts freshly built meshes into the reused mesh of their colour, making one the first time a
   * colour is seen, and empties the meshes of colours no longer drawn.
   */
  private void show(Map<Integer, MeshBuilder> built, Map<Integer, TriangleMesh> meshes,
      double opacity) {
    for (Map.Entry<Integer, MeshBuilder> e : built.entrySet()) {
      TriangleMesh mesh = meshes.get(e.getKey());
      if (mesh == null) {
        mesh = new TriangleMesh(VertexFormat.POINT_NORMAL_TEXCOORD);
        MeshView view = new MeshView(mesh);
        view.setMaterial(FxMeshes.glow(FxMeshes.rgb(e.getKey(), opacity)));
        view.setCullFace(CullFace.NONE);
        meshes.put(e.getKey(), mesh);
        lines.getChildren().add(view);
      }
      FxMeshes.update(mesh, e.getValue().toArray());
    }
    for (Map.Entry<Integer, TriangleMesh> e : meshes.entrySet()) {
      if (!built.containsKey(e.getKey())) {
        FxMeshes.update(e.getValue(), new float[0]);
      }
    }
  }

  /**
   * Marks a drone low on battery or on its way home: a ring round it that pulses in the phase's
   * colour and, on the way home, a dashed line down to its pad and a pulsing ring on the pad, so
   * the way home is easy to follow.
   */
  private void drawPhase(Map<Integer, MeshBuilder> byColour, DroneSnapshot d, double[] centre,
      DronePhase phase, double width) {
    MeshBuilder mark = byColour.computeIfAbsent(rgb(phase.colour()), c -> new MeshBuilder());
    double beat = 0.5 + 0.5 * Math.sin(pulseClock * PULSE_RATE);
    Lines.ring(mark, centre[0], centre[1], centre[2], SELECTION_RING_RADIUS * (1.2 + 0.5 * beat),
        RING_SEGMENTS * 2, width * 1.6);
    if (phase != DronePhase.RETURNING_HOME) {
      return;
    }
    Vector3D home = d.home();
    double[] pad = {home.x(), home.y(), 0.3};
    double length = Math.sqrt(Math.pow(pad[0] - centre[0], 2) + Math.pow(pad[1] - centre[1], 2)
        + Math.pow(pad[2] - centre[2], 2));
    int dashes = (int) Math.min(80, Math.floor(length / HOME_DASH));
    for (int i = 0; i < dashes; i += 2) { // every other piece, so the line is dashed
      double a = (double) i / dashes;
      double b = (double) (i + 1) / dashes;
      Lines.segment(mark, lerp(centre, pad, a), lerp(centre, pad, b), width);
    }
    Lines.ring(mark, home.x(), home.y(), 0.15, PAD_RADIUS * (1.4 + 0.6 * beat),
        RING_SEGMENTS * 2, width * 1.6);
  }

  /** A ring that spreads on the ground where a parcel just came down, for a moment. */
  private void drawDropRipples(Map<Integer, MeshBuilder> byColour, WorldSnapshot s,
      double width) {
    List<Double> drops = s.events().stream()
        .filter(e -> e.kind() == FlightEvent.Kind.PAYLOAD_DROPPED).map(FlightEvent::time)
        .toList();
    List<Vector3D> spots = s.parcels();
    for (int i = 0; i < Math.min(drops.size(), spots.size()); i++) {
      double age = s.time() - drops.get(i);
      if (age < 0 || age > RIPPLE_SECONDS) {
        continue;
      }
      double grown = age / RIPPLE_SECONDS;
      MeshBuilder ring = byColour.computeIfAbsent(Parcels.TAPE, c -> new MeshBuilder());
      Vector3D at = spots.get(i);
      for (int k = 0; k < 2; k++) { // two rings, one after the other
        double r = RIPPLE_RADIUS * Math.max(0.05, grown - k * 0.3);
        Lines.ring(ring, at.x(), at.y(), 0.2, r, RING_SEGMENTS * 3, width * 1.4);
      }
    }
  }

  private static double[] lerp(double[] a, double[] b, double t) {
    return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t,
        a[2] + (b[2] - a[2]) * t};
  }

  private static int rgb(String css) {
    return Integer.parseInt(css.substring(1), 16);
  }

  /** Draws the parcels the drones carry and the ones they have delivered, in lit cardboard. */
  private void drawParcels(WorldSnapshot s) {
    Map<Integer, MeshBuilder> built = Parcels.of(s);
    for (Map.Entry<Integer, MeshBuilder> e : built.entrySet()) {
      TriangleMesh mesh = parcelMeshes.computeIfAbsent(e.getKey(), colour -> {
        TriangleMesh made = new TriangleMesh(VertexFormat.POINT_NORMAL_TEXCOORD);
        MeshView view = new MeshView(made);
        view.setMaterial(FxMeshes.material(FxMeshes.rgb(colour)));
        view.setMouseTransparent(true);
        parcels.getChildren().add(view);
        return made;
      });
      FxMeshes.update(mesh, e.getValue().toArray());
    }
    for (Map.Entry<Integer, TriangleMesh> e : parcelMeshes.entrySet()) {
      if (!built.containsKey(e.getKey())) {
        FxMeshes.update(e.getValue(), new float[0]);
      }
    }
  }

  /** Moves each drone's name tag next to it on screen; tags are made once and reused. */
  private void drawLabels(WorldSnapshot s) {
    CameraFrame frame = new CameraFrame(orbit.eye(), orbit.target());
    for (DroneSnapshot d : s.drones()) {
      Label label = labelsById.computeIfAbsent(d.id(), id -> newLabel(nodes.get(id)));
      double[] c = DroneMotion.visualCentre(d);
      double[] at = frame.project(new double[] {c[0], c[1], c[2] + LABEL_LIFT}, FIELD_OF_VIEW,
          viewWidth(), viewHeight());
      boolean onScreen = at != null && at[0] >= 0 && at[1] >= 0 && at[0] <= getWidth()
          && at[1] <= getHeight();
      label.setVisible(onScreen);
      if (onScreen) {
        DronePhase phase = DronePhase.of(d, s.events());
        boolean alert = phase != DronePhase.NORMAL;
        label.setText(d.id() + "  " + (alert ? phase.tag(d) : d.state()));
        label.pseudoClassStateChanged(ALERT, alert);
        // inline, as the style sheet would win over a colour set from code
        String style = alert ? "-fx-border-color: " + phase.colour() + "; -fx-text-fill: "
            + phase.colour() + ";" : (String) label.getUserData();
        if (!style.equals(label.getStyle())) { // restyling every frame would be slow
          label.setStyle(style);
        }
        label.relocate(at[0] + 8, at[1] - 20);
      }
    }
  }

  private Label newLabel(DroneNode node) {
    Label label = new Label();
    label.getStyleClass().add("drone-tag");
    label.setUserData(String.format("-fx-border-color: #%06X;", node.motion.colour()));
    label.setStyle((String) label.getUserData());
    labels.getChildren().add(label);
    return label;
  }

  /** The shapes of one drone, moved every frame. */
  private static final class DroneNode {
    private final Group group = new Group();
    private final DroneMotion motion;
    private final Affine model = new Affine();
    private final Affine[] spinners;
    private final MeshView body;
    private final boolean plane;
    private final double[][] motors;
    private final Color colour;
    private final Color crashedColour;
    private final PhongMaterial bodyMaterial;
    private final double modelScale;
    private final Affine shadowPlace = new Affine();
    private final PhongMaterial shadowMaterial;
    private boolean shownCrashed;

    DroneNode(DroneSnapshot d, int rgb) {
      motion = new DroneMotion(rgb);
      colour = FxMeshes.rgb(rgb);
      crashedColour = colour.deriveColor(0, 1, 0.45, 1);
      plane = DroneMotion.isPlane(d);
      modelScale = plane ? DroneMotion.PLANE_SCALE : DroneMotion.QUAD_SCALE;
      boolean hex = DroneMotion.isHex(d);
      Vector3D home = d.home();
      MeshView pad = FxMeshes.view(new MeshBuilder().append(PAD,
          Mat4.mul(Mat4.translation(home.x(), home.y(), 0.04),
              Mat4.scale(PAD_RADIUS, PAD_RADIUS, 1))).toArray(), FxMeshes.rgb(PAD_COLOUR));
      Group craft = new Group();
      craft.getTransforms().add(model);
      if (plane) {
        body = FxMeshes.view(PLANE_BODY, colour);
        motors = new double[0][];
        Affine spin = new Affine();
        MeshView prop = FxMeshes.view(PROPELLER, FxMeshes.rgb(DARK));
        prop.getTransforms().add(spin);
        spinners = new Affine[] {spin};
        craft.getChildren().addAll(body, FxMeshes.view(PLANE_DETAILS, FxMeshes.rgb(DARK)),
            prop);
      } else {
        body = FxMeshes.view(hex ? HEX_BODY : QUAD_BODY, colour);
        craft.getChildren().addAll(FxMeshes.view(hex ? HEX_FRAME : QUAD_FRAME,
            FxMeshes.rgb(DARK)), body);
        motors = DroneMotion.motorsOf(d);
        spinners = new Affine[motors.length];
        for (int m = 0; m < motors.length; m++) {
          spinners[m] = new Affine();
          MeshView rotor = FxMeshes.view(ROTOR_BLADES, FxMeshes.rgb(ROTOR));
          rotor.getTransforms().add(spinners[m]);
          craft.getChildren().add(rotor);
        }
      }
      bodyMaterial = (PhongMaterial) body.getMaterial();
      MeshView shadow = FxMeshes.view(SQUARE, SHADOW);
      shadow.getTransforms().add(shadowPlace);
      shadowMaterial = (PhongMaterial) shadow.getMaterial();
      group.getChildren().addAll(pad, shadow, craft);
    }

    /** A soft dark disc on the ground under the drone: wider and fainter the higher it is. */
    private void placeShadow(DroneSnapshot d) {
      Vector3D p = d.position();
      double height = Math.max(0, p.z());
      double radius = d.radius() * modelScale * (1.1 + height * 0.02);
      FxMeshes.set(shadowPlace, Mat4.mul(Mat4.translation(p.x(), p.y(), 0.07),
          Mat4.scale(radius, radius, 1)));
      double alpha = Math.max(0.08, 0.5 - height * 0.008);
      shadowMaterial.setDiffuseColor(Color.color(SHADOW.getRed(), SHADOW.getGreen(),
          SHADOW.getBlue(), alpha));
    }

    void update(DroneSnapshot d, double dt) {
      motion.update(d, dt);
      FxMeshes.set(model, motion.model(d));
      placeShadow(d);
      double angle = motion.rotorAngle();
      if (plane) {
        double[] at = DroneModels.PLANE_PROPELLER;
        FxMeshes.set(spinners[0], Mat4.mul(Mat4.translation(at[0], at[1], at[2]),
            Mat4.rotationX(angle)));
      } else {
        for (int m = 0; m < motors.length; m++) {
          double[] at = motors[m];
          double spin = (m % 2 == 0 ? 1 : -1) * angle;
          FxMeshes.set(spinners[m], Mat4.mul(Mat4.translation(at[0], at[1],
              at[2] + DroneModels.ROTOR_HEIGHT + 0.004), Mat4.rotationZ(spin + m)));
        }
      }
      boolean crashed = d.crashed();
      if (crashed != shownCrashed) {
        shownCrashed = crashed;
        bodyMaterial.setDiffuseColor(crashed ? crashedColour : colour);
      }
    }
  }
}
