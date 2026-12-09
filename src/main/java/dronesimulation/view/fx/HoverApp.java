package dronesimulation.view.fx;

import dronesimulation.controller.HoverFacade;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.SimulationView;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.scene.World3D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import javafx.util.Duration;
import javax.imageio.ImageIO;

/**
 * The Hover window: a toolbar on top, the simulation below, as a 3D view or as the top-down
 * and side views, and a side panel with the selected drone's status and the event log. It runs the simulation through the {@link HoverFacade} once per frame and
 * shows the read-only snapshot it gets back; it never changes the model itself.
 */
public final class HoverApp extends Application implements SimulationView {

  /** The window title. */
  public static final String TITLE = "Hover drone flight simulator";

  /** The longest frame the simulation is moved on by, so a stall does not jump far ahead. */
  private static final double MAX_FRAME_SECONDS = 0.1;

  /**
   * What the window needs from the program that opens it.
   *
   * @param hover the simulation
   * @param screenshot if not {@code null}, save pictures of the views here and close
   * @param screenshotAt how many simulated seconds to wait before the pictures
   * @param reportAt after how many simulated seconds to pause and show the outcome card, if the
   *     drones have not all come down before
   */
  public record Setup(HoverFacade hover, Path screenshot, double screenshotAt, double reportAt) {

    /**
     * Checks the setup.
     *
     * @throws NullPointerException if the facade is missing
     */
    public Setup {
      Objects.requireNonNull(hover, "hover");
    }
  }

  private static Setup setup;

  private final DroneSelection selection = new DroneSelection();
  private final DronePalette palette = new DronePalette();
  private HoverFacade hover;
  private World3D world3d;
  private PlanView top;
  private PlanView side;
  private StackPane viewArea;
  private Node pane3d;
  private Node plans;
  private ToggleButton show3d;
  private ToggleButton show2d;
  private SidePanel panel;
  private OutcomeCard card;
  private Label clock;
  private Label status;
  private ToggleGroup speeds;
  private Button play;
  private ComboBox<String> drones;
  private AnimationTimer loop;
  private Stage stage;
  private WorldSnapshot latest;
  private boolean reported;
  private boolean shooting;

  /** Creates the window; JavaFX calls this when the application starts. */
  public HoverApp() {
    // built in start()
  }

  /**
   * Opens the window and runs the simulation until the window closes.
   *
   * @param how what the window needs
   */
  public static void open(Setup how) {
    setup = Objects.requireNonNull(how, "setup");
    Application.launch(HoverApp.class);
  }

  @Override
  public void start(Stage primary) {
    stage = primary;
    hover = setup.hover();
    world3d = new World3D(selection, palette);
    top = new PlanView(PlanView.Projection.TOP, selection, palette);
    side = new PlanView(PlanView.Projection.SIDE, selection, palette);
    pane3d = new StackPane(world3d, overlay3d());
    StackPane twoD = new StackPane(new SplitPane(top, side));
    twoD.setPadding(new Insets(52, 0, 0, 0)); // room for the view switcher
    plans = twoD;
    viewArea = new StackPane(pane3d);
    panel = new SidePanel(selection);
    card = new OutcomeCard(this::replay);
    StackPane centre = new StackPane(viewArea, viewSwitcher(), card);
    BorderPane root = new BorderPane(centre, topBar(), panel, null, null);

    Scene scene = new Scene(root, 1440, 860);
    scene.getStylesheets().add(
        Objects.requireNonNull(HoverApp.class.getResource("hover.css")).toExternalForm());
    stage.setTitle(TITLE);
    stage.setScene(scene);
    stage.setMinWidth(980);
    stage.setMinHeight(620);
    stage.setOnCloseRequest(e -> {
      loop.stop();
      world3d.stop();
      Platform.exit();
    });
    stage.show();

    show(hover.snapshot());
    loop = new AnimationTimer() {
      private long last;

      @Override
      public void handle(long now) {
        double seconds = last == 0 ? 0 : Math.min(MAX_FRAME_SECONDS, (now - last) / 1e9);
        last = now;
        show(hover.advance(seconds));
      }
    };
    loop.start();
  }

  /** The bar across the top: name, run controls, speed, report and the clock. */
  private HBox topBar() {
    SVGPath mark = Icons.of(Icons.MARK);
    mark.getStyleClass().setAll("brand-mark");
    Label brand = new Label("Hover", mark);
    brand.getStyleClass().add("brand");
    brand.setGraphicTextGap(8);
    Label sub = new Label("drone flight simulator");
    sub.getStyleClass().add("brand-sub");
    VBox name = new VBox(-2, brand, sub);

    play = iconButton(Icons.PAUSE, "Pause or resume (Space)", this::togglePause);
    Button step = iconButton(Icons.STEP, "One 0.01 s step (S)", () -> show(hover.stepOnce()));
    Button reset = iconButton(Icons.RESET, "Start the run again (R)", () -> show(hover.reset()));
    HBox transport = group(play, step, reset);

    Label speedName = new Label("Speed");
    speedName.getStyleClass().add("muted");
    speeds = new ToggleGroup();
    HBox speedGroup = group(speedName);
    for (double scale : SPEED_STEPS) {
      ToggleButton choice = new ToggleButton(formatSpeed(scale));
      choice.setUserData(scale);
      choice.setToggleGroup(speeds);
      choice.setSelected(scale == 1);
      choice.getStyleClass().add("speed-choice");
      speedGroup.getChildren().add(choice);
    }
    speedGroup.getStyleClass().add("segmented-bar");
    speedName.setStyle("-fx-padding: 0 4 0 4;");
    Tooltip.install(speedGroup, new Tooltip("Simulation speed (+ and -)"));
    speeds.selectedToggleProperty().addListener((seen, was, now) -> {
      if (now == null) {
        was.setSelected(true); // a speed is always chosen
        return;
      }
      hover.setSpeed((Double) now.getUserData());
    });

    drones = new ComboBox<>();
    drones.setPromptText("Select drone");
    drones.setOnAction(e -> selection.set(drones.getValue()));
    selection.onChange(drones::setValue);

    Button report = new Button("Report", Icons.of(Icons.REPORT));
    report.getStyleClass().add("ghost");
    report.setTooltip(new Tooltip("Pause and show how the flights went"));
    report.setOnAction(e -> showReport());

    clock = new Label();
    clock.getStyleClass().add("clock");
    status = new Label();
    status.getStyleClass().add("chip");
    Region gap = new Region();
    HBox.setHgrow(gap, Priority.ALWAYS);
    HBox bar = new HBox(name, new Separator(Orientation.VERTICAL), transport, speedGroup, drones,
        gap, report, status, clock);
    bar.getStyleClass().add("top-bar");
    return bar;
  }

  /** The 3D / 2D switch over the top left of the views. */
  private Node viewSwitcher() {
    ToggleGroup which = new ToggleGroup();
    show3d = new ToggleButton("3D view");
    show2d = new ToggleButton("Top and side");
    show3d.setToggleGroup(which);
    show2d.setToggleGroup(which);
    show3d.setSelected(true);
    which.selectedToggleProperty().addListener((seen, was, now) -> {
      if (now == null) {
        was.setSelected(true); // one view is always shown
        return;
      }
      viewArea.getChildren().setAll(now == show3d ? pane3d : plans);
    });
    HBox switcher = new HBox(show3d, show2d);
    switcher.getStyleClass().add("segmented");
    switcher.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    StackPane.setAlignment(switcher, Pos.TOP_LEFT);
    StackPane.setMargin(switcher, new Insets(12));
    return switcher;
  }

  /** The camera controls and the mouse hint floating over the 3D view. */
  private Node overlay3d() {
    CheckBox follow = new CheckBox("Follow selected");
    follow.setOnAction(e -> world3d.setFollowing(follow.isSelected()));
    Button overview = new Button("Overview", Icons.of(Icons.HOME));
    overview.setOnAction(e -> {
      world3d.overview();
      follow.setSelected(false);
    });
    HBox camera = new HBox(follow, overview);
    camera.getStyleClass().add("glass");
    camera.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    StackPane.setAlignment(camera, Pos.TOP_RIGHT);
    StackPane.setMargin(camera, new Insets(12));
    Label hint = new Label("Drag to turn  \u00B7  right-drag to move  \u00B7  scroll to zoom");
    hint.getStyleClass().addAll("glass", "hint");
    hint.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    StackPane.setAlignment(hint, Pos.BOTTOM_LEFT);
    StackPane.setMargin(hint, new Insets(12));
    StackPane layer = new StackPane(camera, hint);
    layer.setPickOnBounds(false);
    return layer;
  }

  private static HBox group(Node... nodes) {
    HBox box = new HBox(nodes);
    box.getStyleClass().add("bar-group");
    return box;
  }

  private static Button iconButton(String icon, String tip, Runnable action) {
    Button button = new Button(null, Icons.of(icon));
    button.getStyleClass().add("icon-button");
    button.setTooltip(new Tooltip(tip));
    button.setOnAction(e -> action.run());
    return button;
  }

  private static String formatSpeed(double scale) {
    if (scale == 0.25) {
      return "\u00BC\u00D7";
    }
    if (scale == 0.5) {
      return "\u00BD\u00D7";
    }
    return String.format(Locale.ROOT, "%.0f\u00D7", scale);
  }


  private void togglePause() {
    hover.togglePause();
    show(hover.snapshot());
  }

  /** Pauses the simulation and shows the outcome card with the report so far. */
  private void showReport() {
    if (!hover.snapshot().paused()) {
      hover.togglePause();
    }
    card.show(hover.report());
    show(hover.snapshot());
  }

  /** Starts the run again from the beginning and lets it play. */
  private void replay() {
    if (hover.reset().paused()) {
      hover.togglePause();
    }
    show(hover.snapshot());
  }

  @Override
  public void render(WorldSnapshot snapshot) {
    Platform.runLater(() -> show(snapshot));
  }

  private void show(WorldSnapshot snapshot) {
    if (latest != null && snapshot.time() < latest.time()) {
      palette.clear(); // the simulation went back: reset or a jump
      reported = false;
      card.hide();
    }
    latest = snapshot;
    List<String> ids = snapshot.drones().stream().map(DroneSnapshot::id).toList();
    if (!drones.getItems().equals(ids)) {
      drones.getItems().setAll(ids);
    }
    clock.setText(String.format(Locale.ROOT, "%7.2f s", snapshot.time()));
    play.setGraphic(Icons.of(snapshot.paused() ? Icons.PLAY : Icons.PAUSE));
    status.setText(snapshot.paused() ? "PAUSED" : "LIVE");
    status.getStyleClass().removeAll("live", "paused");
    status.getStyleClass().add(snapshot.paused() ? "paused" : "live");
    world3d.update(snapshot);
    top.update(snapshot);
    side.update(snapshot);
    panel.update(snapshot);
    if (!reported && !card.showing()
        && (snapshot.time() >= setup.reportAt() || hover.report().finished())) {
      reported = true;
      showReport();
    }
    if (setup.screenshot() != null && !shooting && snapshot.time() >= setup.screenshotAt()) {
      shooting = true;
      takeScreenshots();
    }
  }

  private void takeScreenshots() {
    Path base = setup.screenshot();
    String name = base.getFileName().toString().replaceFirst("\\.png$", "");
    Path dir = base.toAbsolutePath().getParent();
    after(0.8, () -> {
      save(dir.resolve(name + "-3d.png"));
      show2d.setSelected(true);
      after(0.8, () -> {
        save(dir.resolve(name + "-2d.png"));
        stage.getOnCloseRequest().handle(null);
      });
    });
  }

  private static void after(double seconds, Runnable action) {
    PauseTransition wait = new PauseTransition(Duration.seconds(seconds));
    wait.setOnFinished(e -> action.run());
    wait.play();
  }

  private void save(Path file) {
    WritableImage image = stage.getScene().snapshot(null);
    int w = (int) image.getWidth();
    int h = (int) image.getHeight();
    int[] pixels = new int[w * h];
    image.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), pixels, 0,
        w);
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    out.setRGB(0, 0, w, h, pixels, 0, w);
    try {
      ImageIO.write(out, "png", file.toFile());
      System.out.println("Saved " + file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
