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
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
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
  private SidePanel panel;
  private OutcomeCard card;
  private boolean reported;
  private TabPane views;
  private Label clock;
  private Button pause;
  private ComboBox<String> drones;
  private AnimationTimer loop;
  private Stage stage;
  private WorldSnapshot latest;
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

    CheckBox follow = new CheckBox("Follow selected drone");
    follow.setOnAction(e -> world3d.setFollowing(follow.isSelected()));
    Button overview = button("Overview", () -> {
      world3d.overview();
      follow.setSelected(false);
    });
    Label help = new Label("Drag to turn, right-drag to move, scroll to zoom");
    help.setStyle("-fx-text-fill: #64748B;");
    HBox bar3d = new HBox(10, follow, overview, help);
    bar3d.setAlignment(Pos.CENTER_LEFT);
    bar3d.setPadding(new Insets(4, 8, 4, 8));
    BorderPane pane3d = new BorderPane(world3d, bar3d, null, null, null);
    SplitPane plans = new SplitPane(top, side);
    views = new TabPane(new Tab("3D view", pane3d), new Tab("Top and side views", plans));
    views.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

    panel = new SidePanel(selection);
    card = new OutcomeCard(this::replay);
    StackPane centre = new StackPane(views, card);
    BorderPane root = new BorderPane(centre, toolbar(), panel, null, null);
    stage.setTitle(TITLE);
    stage.setScene(new Scene(root, 1280, 800));
    stage.setMinWidth(800);
    stage.setMinHeight(560);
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

  private HBox toolbar() {
    pause = button("Pause", () -> {
      boolean paused = hover.togglePause();
      pause.setText(paused ? "Resume" : "Pause");
    });
    Button step = button("Step", () -> show(hover.stepOnce()));
    Button reset = button("Reset", () -> show(hover.reset()));
    Button report = button("Report", this::showReport);
    ComboBox<Double> speed = new ComboBox<>();
    speed.getItems().addAll(SPEED_STEPS);
    speed.setValue(1.0);
    speed.setOnAction(e -> hover.setSpeed(speed.getValue()));
    drones = new ComboBox<>();
    drones.setPromptText("Select drone");
    drones.setOnAction(e -> selection.set(drones.getValue()));
    selection.onChange(drones::setValue);
    clock = new Label();
    clock.setStyle("-fx-font-family: monospace;");
    Region gap = new Region();
    HBox.setHgrow(gap, Priority.ALWAYS);
    HBox bar = new HBox(8, pause, step, reset, report, new Label("Speed"), speed, drones, gap, clock);
    bar.setAlignment(Pos.CENTER_LEFT);
    bar.setPadding(new Insets(6, 8, 6, 8));
    return bar;
  }

  /** Pauses the simulation and shows the outcome card with the report so far. */
  private void showReport() {
    if (!hover.snapshot().paused()) {
      hover.togglePause();
      pause.setText("Resume");
    }
    card.show(hover.report());
  }

  /** Starts the run again from the beginning and lets it play. */
  private void replay() {
    WorldSnapshot start = hover.reset();
    if (start.paused()) {
      hover.togglePause();
      pause.setText("Pause");
    }
    show(hover.snapshot());
  }

  private static Button button(String text, Runnable action) {
    Button button = new Button(text);
    button.setOnAction(e -> action.run());
    return button;
  }

  @Override
  public void render(WorldSnapshot snapshot) {
    Platform.runLater(() -> show(snapshot));
  }

  private void show(WorldSnapshot snapshot) {
    if (latest != null && snapshot.time() < latest.time()) {
      palette.clear(); // the simulation was reset
      reported = false;
      card.hide();
    }
    latest = snapshot;
    List<String> ids = snapshot.drones().stream().map(DroneSnapshot::id).toList();
    if (!drones.getItems().equals(ids)) {
      drones.getItems().setAll(ids);
    }
    clock.setText(String.format(Locale.ROOT, "t = %6.2f s   speed %.2fx%s", snapshot.time(),
        snapshot.timeScale(), snapshot.paused() ? "   (paused)" : ""));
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
      views.getSelectionModel().select(1);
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
