package dronesimulation.view.scene;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.obstacles.SphereObstacle;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DroneSelection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javafx.animation.AnimationTimer;
import javafx.geometry.Point3D;
import javafx.scene.AmbientLight;
import javafx.scene.DirectionalLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.control.Label;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.Sphere;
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
 */
public final class World3D extends StackPane {

  /** The vertical field of view in degrees. */
  static final double FIELD_OF_VIEW = 50;

  private static final double[] OVERVIEW_TARGET = {20, 0, 10};
  private static final double OVERVIEW_DISTANCE = 125;
  private static final double[] SUN = {0.55, -0.42, 0.72};
  private static final int DARK = 0x24272C;
  private static final int ROTOR = 0x15171A;
  private static final int THRUST = 0xFFDB40;
  private static final int PAD_COLOUR = 0x3A3F47;
  private static final Color SKY = Color.rgb(0xB4, 0xCD, 0xE6);
  private static final Color SHADOW = Color.rgb(0x14, 0x18, 0x1E);

  /** Line width in metres per metre of camera distance, so lines look the same when zooming. */
  private static final double LINE_WIDTH_PER_METRE = 0.0022;
  private static final double MIN_LINE_WIDTH = 0.12;
  private static final double PAD_RADIUS = 1.8;
  private static final double SELECTION_RING_RADIUS = 2.2;
  private static final double TARGET_CROSS_HALF = 1.2;
  /** Metres of thrust arrow per newton of thrust. */
  private static final double THRUST_ARROW_SCALE = 0.12;
  private static final double LABEL_LIFT = 1.6;
  private static final double FOLLOW_DISTANCE = 40;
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
  private static final float[] PAD =
      new MeshBuilder().disc(Mat4.identity(), 1, 0, 40).toArray();

  private final DroneSelection selection;
  private final DronePalette palette;
  private final Group world = new Group();
  private final Group town = new Group();
  private final Group drones = new Group();
  private final Group lines = new Group();
  private final Pane labels = new Pane();
  private final PerspectiveCamera camera = new PerspectiveCamera(true);
  private final Affine cameraPlace = new Affine();
  private final OrbitCamera orbit = new OrbitCamera(OVERVIEW_TARGET, -2.3, 0.5,
      OVERVIEW_DISTANCE);
  private final Map<String, DroneNode> nodes = new HashMap<>();
  private final Map<String, Label> labelsById = new HashMap<>();
  private final Map<Integer, TriangleMesh> lineMeshes = new HashMap<>();
  private final SubScene subScene;
  private final AnimationTimer timer;
  private List<Obstacle> builtFor;
  private WorldSnapshot latest;
  private double lastTime = -1;
  private boolean following;
  private double dragX;
  private double dragY;
  private long lastFrame;
  private Consumer<Vector3D> onSend = point -> { };
  private Consumer<String> onFollow = id -> { };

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
    world.getChildren().addAll(landscape(), town, drones, lines, lights(), camera);
    camera.setFieldOfView(FIELD_OF_VIEW);
    camera.setNearClip(0.3);
    camera.setFarClip(9000);
    camera.getTransforms().add(cameraPlace);
    subScene = new SubScene(world, 800, 600, true, SceneAntialiasing.BALANCED);
    // A solid colour: a gradient fill here breaks the 3D depth test in JavaFX.
    subScene.setFill(SKY);
    subScene.setCamera(camera);
    subScene.widthProperty().bind(widthProperty());
    subScene.heightProperty().bind(heightProperty());
    labels.setMouseTransparent(true);
    getChildren().addAll(subScene, labels);
    setMinSize(200, 150);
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
    following = follow;
    if (!follow) {
      return;
    }
    DroneSnapshot d = selected();
    if (d != null) {
      orbit.moveTo(DroneMotion.visualCentre(d), Math.min(orbit.getDistance(), FOLLOW_DISTANCE));
    }
  }

  /**
   * Tells whether the camera follows the selected drone.
   *
   * @return true when following
   */
  public boolean isFollowing() {
    return following;
  }

  /** Puts the camera back over the whole town. */
  public void overview() {
    following = false;
    orbit.moveTo(OVERVIEW_TARGET, OVERVIEW_DISTANCE);
    placeCamera();
  }

  /** Stops the frame timer, when the window closes. */
  public void stop() {
    timer.stop();
  }

  private static Group landscape() {
    Group land = new Group();
    land.getChildren().addAll(FxMeshes.views(TownBuilder.landscape(200)));
    MeshView water = FxMeshes.view(TownBuilder.water().toArray(),
        FxMeshes.rgb(TownBuilder.WATER, 0.85));
    land.getChildren().add(water);
    return land;
  }

  private static Group lights() {
    // Cool sky light everywhere, a warm sun, and a faint bounce light from the other side so
    // walls facing away from the sun are not flat grey.
    AmbientLight ambient = new AmbientLight(Color.color(0.50, 0.53, 0.60));
    DirectionalLight sun = new DirectionalLight(Color.color(0.70, 0.66, 0.58));
    sun.setDirection(new Point3D(-SUN[0], -SUN[1], -SUN[2]));
    DirectionalLight bounce = new DirectionalLight(Color.color(0.12, 0.13, 0.15));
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
      double[] at = frame.project(DroneMotion.visualCentre(d), FIELD_OF_VIEW, getWidth(),
          getHeight());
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
        getWidth(), getHeight(), height);
    return p == null ? null : new Vector3D(p[0], p[1], p[2]);
  }

  private void installMouse() {
    subScene.setOnMouseMoved(e -> subScene.setCursor(
        droneAt(e.getX(), e.getY()) != null ? Cursor.HAND : Cursor.DEFAULT));
    subScene.setOnMouseClicked(e -> {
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
    subScene.setOnMousePressed(e -> {
      dragX = e.getX();
      dragY = e.getY();
    });
    subScene.setOnMouseDragged(e -> {
      double dx = e.getX() - dragX;
      double dy = e.getY() - dragY;
      dragX = e.getX();
      dragY = e.getY();
      if (e.getButton() == MouseButton.PRIMARY) {
        orbit.orbit(-dx * 0.006, dy * 0.006);
      } else {
        following = false;
        orbit.pan(dx, dy);
      }
      placeCamera();
    });
    subScene.setOnScroll(e -> {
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
    lastTime = s.time();
    if (!s.obstacles().equals(builtFor)) {
      builtFor = s.obstacles();
      rebuildTown(s.obstacles());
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
    DroneSnapshot followed = selected();
    if (following && followed != null) {
      orbit.follow(DroneMotion.visualCentre(followed), dt);
    }
    placeCamera();
    drawLines(s);
    drawLabels(s);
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

  private void rebuildTown(List<Obstacle> obstacles) {
    town.getChildren().setAll(FxMeshes.views(TownBuilder.town(obstacles)));
    for (Obstacle o : obstacles) {
      if (o instanceof SphereObstacle ball) {
        Sphere sphere = new Sphere(ball.getRadius(), 32);
        sphere.setMaterial(FxMeshes.material(FxMeshes.rgb(TownBuilder.BUILDING_COLOURS[2])));
        Vector3D c = ball.getCenter();
        sphere.getTransforms().add(new Affine(1, 0, 0, c.x(), 0, 1, 0, c.y(), 0, 0, 1, c.z()));
        town.getChildren().add(sphere);
      }
    }
  }

  private void drawLines(WorldSnapshot s) {
    Map<Integer, MeshBuilder> byColour = new HashMap<>();
    double width = Math.max(MIN_LINE_WIDTH, orbit.getDistance() * LINE_WIDTH_PER_METRE);
    for (DroneSnapshot d : s.drones()) {
      DroneNode node = nodes.get(d.id());
      MeshBuilder own = byColour.computeIfAbsent(node.motion.colour(), c -> new MeshBuilder());
      Lines.ring(own, d.home().x(), d.home().y(), 0.08, PAD_RADIUS, 32, width);
      Lines.polyline(own, node.motion.trail(), width);
      double[] centre = DroneMotion.visualCentre(d);
      if (d.target() != null && DroneMotion.isActive(d)) {
        targetMarker(own, d.target(), width);
      }
      Vector3D thrust = d.thrust();
      if (thrust.magnitude() > 0.1 && !DroneMotion.isCrashed(d)) {
        Vector3D tip = new Vector3D(centre[0], centre[1], centre[2])
            .add(thrust.scale(THRUST_ARROW_SCALE));
        Lines.segment(byColour.computeIfAbsent(THRUST, c -> new MeshBuilder()), centre,
            new double[] {tip.x(), tip.y(), tip.z()}, width);
      }
      if (d.id().equals(selection.get())) {
        Lines.ring(own, centre[0], centre[1], centre[2], SELECTION_RING_RADIUS, 32, width);
      }
    }
    for (Map.Entry<Integer, MeshBuilder> e : byColour.entrySet()) {
      TriangleMesh mesh = lineMeshes.get(e.getKey());
      if (mesh == null) {
        mesh = new TriangleMesh(VertexFormat.POINT_NORMAL_TEXCOORD);
        MeshView view = new MeshView(mesh);
        view.setMaterial(FxMeshes.glow(FxMeshes.rgb(e.getKey(), 0.9)));
        view.setCullFace(CullFace.NONE);
        lineMeshes.put(e.getKey(), mesh);
        lines.getChildren().add(view);
      }
      FxMeshes.update(mesh, e.getValue().toArray());
    }
    for (Map.Entry<Integer, TriangleMesh> e : lineMeshes.entrySet()) {
      if (!byColour.containsKey(e.getKey())) {
        FxMeshes.update(e.getValue(), new float[0]);
      }
    }
  }

  /** A cross at the target point, with a dashed line down to the ground under it. */
  private static void targetMarker(MeshBuilder lines, Vector3D target, double width) {
    double x = target.x();
    double y = target.y();
    double z = target.z();
    double r = TARGET_CROSS_HALF;
    Lines.segment(lines, new double[] {x - r, y, z}, new double[] {x + r, y, z}, width);
    Lines.segment(lines, new double[] {x, y - r, z}, new double[] {x, y + r, z}, width);
    Lines.segment(lines, new double[] {x, y, z - r}, new double[] {x, y, z + r}, width);
    for (double dash = 0; dash < z; dash += 2) {
      Lines.segment(lines, new double[] {x, y, dash},
          new double[] {x, y, Math.min(dash + 1, z)}, width * 0.6);
    }
  }

  /** Moves each drone's name tag next to it on screen; tags are made once and reused. */
  private void drawLabels(WorldSnapshot s) {
    CameraFrame frame = new CameraFrame(orbit.eye(), orbit.target());
    for (DroneSnapshot d : s.drones()) {
      Label label = labelsById.computeIfAbsent(d.id(), id -> newLabel(nodes.get(id)));
      double[] c = DroneMotion.visualCentre(d);
      double[] at = frame.project(new double[] {c[0], c[1], c[2] + LABEL_LIFT}, FIELD_OF_VIEW,
          getWidth(), getHeight());
      boolean onScreen = at != null && at[0] >= 0 && at[1] >= 0 && at[0] <= getWidth()
          && at[1] <= getHeight();
      label.setVisible(onScreen);
      if (onScreen) {
        label.setText(d.id() + "  " + d.state());
        label.relocate(at[0] + 8, at[1] - 20);
      }
    }
  }

  private Label newLabel(DroneNode node) {
    Label label = new Label();
    label.setStyle(String.format("-fx-background-color: rgba(15,20,28,0.62);"
        + " -fx-text-fill: white; -fx-padding: 1 6 1 6; -fx-background-radius: 4;"
        + " -fx-font-size: 11px; -fx-border-color: #%06X; -fx-border-radius: 4;"
        + " -fx-border-width: 0 0 0 3;", node.motion.colour()));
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
      MeshView shadow = FxMeshes.view(PAD, SHADOW);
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
      boolean crashed = DroneMotion.isCrashed(d);
      if (crashed != shownCrashed) {
        shownCrashed = crashed;
        bodyMaterial.setDiffuseColor(crashed ? crashedColour : colour);
      }
    }
  }
}
