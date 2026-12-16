package dronesimulation.view.fx;

import dronesimulation.controller.DemoScenario;
import dronesimulation.controller.Demonstration;
import dronesimulation.controller.Demonstrations;
import dronesimulation.controller.FleetEdits;
import dronesimulation.controller.HoverFacade;
import dronesimulation.controller.ReturnHome;
import dronesimulation.controller.Wind;
import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.SimulationView;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.EventAlerts;
import dronesimulation.view.panel.MissionSummary;
import dronesimulation.view.panel.StatusLines;
import dronesimulation.view.scene.World3D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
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
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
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

  /** The accent of a toast that says something could not be done. */
  private static final String WARNING = "#FBBF24";

  /** The oldest an event can be, in simulated seconds, and still pop up. */
  private static final double TOAST_AGE = 1.0;

  /** The longest frame the simulation is moved on by, so a stall does not jump far ahead. */
  private static final double MAX_FRAME_SECONDS = 0.1;

  /**
   * What the window needs from the program that opens it.
   *
   * @param hover the simulation
   * @param screenshot if not {@code null}, save pictures of the views here and close
   * @param screenshotAt how many simulated seconds to wait before the pictures; they are taken
   *     earlier if the outcome card stops the run first
   * @param reportAt after how many simulated seconds to pause and show the outcome card, if the
   *     drones have not all come down, and the demonstration has not reached its outcome, before;
   *     a demonstration flown by hand is not stopped at this time
   * @param seed the seed of the demo's gusts
   * @param wind the wind to start with: speed, direction and gusts
   * @param demo the demonstration to start on, from 1, or 0 to choose from the seed and wind
   * @param returnHome whether drones are sent home on low battery, or {@code null} for the
   *     demonstration's own setting
   * @param parcel the weight of the delivery's parcel in kg, or {@code null} for the usual one
   */
  public record Setup(HoverFacade hover, Path screenshot, double screenshotAt, double reportAt,
      long seed, Wind wind, int demo, Boolean returnHome, Double parcel) {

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
  private ScenarioCard scenario;
  private Demonstration demonstration;
  /** The drones the user added to the demonstration or took away. */
  private FleetEdits fleet = FleetEdits.NONE;
  private long runSeed;
  private Wind runWind;
  /** Whether drones are sent home on low battery in this run (FR16). */
  private boolean returnHome;
  /** The weight of the delivery's parcel in this run, in kg; 0 if the demonstration has none. */
  private double parcel;
  private OutcomeCard card;
  private Label clock;
  private Label status;
  private ToggleGroup speeds;
  private Button play;
  private CheckBox follow;
  private Toasts toasts;
  private final Banner banner = new Banner();
  private HelpCard help;
  private int eventsSeen;
  private TimelineBar timeline;
  private double furthest;
  private List<FlightEvent> knownEvents = List.of();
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
    PixelFonts.load(); // before any styled control, so the stylesheet finds the fonts
    world3d = new World3D(selection, palette);
    top = new PlanView(PlanView.Projection.TOP, selection, palette);
    side = new PlanView(PlanView.Projection.SIDE, selection, palette);
    pane3d = new StackPane(world3d, overlay3d());
    StackPane twoD = new StackPane(new SplitPane(top, side));
    twoD.setPadding(new Insets(52, 0, 0, 0)); // room for the view switcher
    plans = twoD;
    viewArea = new StackPane(pane3d);
    // A demonstration asked for on the command line starts with the seed and wind given.
    // Otherwise a seed or wind given is for the town: start in free flight with it; and with
    // neither, start where the use case does, on an empty world.
    boolean custom = setup.seed() != DemoScenario.DEFAULT_SEED
        || !setup.wind().equals(DemoScenario.DEFAULT_WIND);
    if (setup.demo() > 0) {
      demonstration = Demonstrations.ALL.get(setup.demo() - 1);
      custom = true;
    } else {
      demonstration = custom ? Demonstrations.FREE : Demonstrations.EMPTY;
    }
    long seed = custom ? setup.seed() : demonstration.seed();
    Wind wind = custom ? setup.wind() : demonstration.wind();
    runSeed = seed;
    runWind = wind;
    returnHome = setup.returnHome() != null ? setup.returnHome()
        : ReturnHome.isOn(demonstration.factory(seed, wind));
    parcel = setup.parcel() != null ? setup.parcel() : usualParcel(demonstration);
    hover.load(ReturnHome.set(demonstration.factory(seed, wind, parcel), returnHome));
    scenario = new ScenarioCard(seed, wind, this::newRun);
    scenario.showReturnHome(returnHome);
    scenario.setOnReturnHome(this::switchReturnHome);
    showParcel();
    scenario.setOnParcel(this::weighParcel);
    DemonstrationCard demos = new DemonstrationCard(Demonstrations.ALL, demonstration,
        this::pickDemonstration);
    FleetCard fleetCard = new FleetCard(selection, this::addDrone, this::removeDrone);
    panel = new SidePanel(selection, palette, this::follow, demos, scenario, fleetCard,
        new MissionEditorCard.Actions(hover::checkMission, hover::flyMission));
    card = new OutcomeCard(this::replay);
    toasts = new Toasts();
    StackPane.setAlignment(toasts, Pos.TOP_RIGHT);
    StackPane.setMargin(toasts, new Insets(172, 14, 0, 0)); // below the banner
    world3d.setOnSend(this::sendSelected);
    world3d.setOnFollow(this::follow);
    top.setOnSend(this::sendSelected);
    side.setOnSend(this::sendSelected);
    help = new HelpCard();
    StackPane.setAlignment(banner, Pos.TOP_CENTER);
    StackPane.setMargin(banner, new Insets(58, 0, 0, 0));
    StackPane centre = new StackPane(viewArea, viewSwitcher(), toasts, banner, card, help);
    timeline = new TimelineBar(this::seek);
    ScrollPane sideScroll = new ScrollPane(panel);
    sideScroll.setFitToWidth(true);
    sideScroll.setFitToHeight(true);
    sideScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    sideScroll.getStyleClass().add("side-scroll");
    BorderPane root = new BorderPane(centre, topBar(), sideScroll, timeline, null);

    Scene scene = new Scene(root, 1440, 860);
    scene.getStylesheets().add(
        Objects.requireNonNull(HoverApp.class.getResource("hover.css")).toExternalForm());
    scene.addEventFilter(KeyEvent.KEY_PRESSED, this::shortcut);
    // clicking the views takes the keyboard back from the seed field, for the shortcuts
    centre.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> root.requestFocus());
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
    root.requestFocus();

    show(hover.snapshot());
    followIfAlone(latest);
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
    Button reset = iconButton(Icons.RESET,
        "Run it again from the start, with your orders: it plays exactly the same (R)",
        this::restart);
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


    Button helpButton = iconButton(Icons.HELP, "Keys and mouse (H)", () -> help.toggle());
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
    HBox bar = new HBox(name, new Separator(Orientation.VERTICAL), transport, speedGroup, gap,
        report, helpButton, status, clock);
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
    follow = new CheckBox("Follow selected");
    follow.setOnAction(e -> world3d.setFollowing(follow.isSelected()));
    world3d.setOnStopFollowing(() -> follow.setSelected(false));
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
    Label hint = new Label("Click a drone to select  \u00B7  double-click the ground to send it"
        + "  \u00B7  drag to turn  \u00B7  right-drag to move  \u00B7  scroll to zoom");
    hint.getStyleClass().addAll("glass", "hint");
    hint.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    StackPane.setAlignment(hint, Pos.BOTTOM_LEFT);
    StackPane.setMargin(hint, new Insets(12));
    StackPane layer = new StackPane(camera, hint);
    layer.setPickOnBounds(false);
    return layer;
  }

  /** Sends the selected drone to a point the user double-clicked. */
  private void sendSelected(Vector3D point) {
    String id = selection.get();
    if (id == null) {
      toasts.show("Select a drone first, then double-click where it should go", WARNING);
      return;
    }
    Vector3D target = new Vector3D(point.x(), point.y(),
        Math.max(SimulationEngine.MIN_ORDER_ALTITUDE, point.z()));
    boolean sent;
    try {
      sent = hover.flyTo(id, target);
    } catch (IllegalArgumentException refused) { // for example a point inside a building
      toasts.show(refused.getMessage(), WARNING);
      return;
    }
    if (sent) {
      WorldSnapshot now = hover.snapshot();
      // the drone's own target: a plane circles no lower than 15 m, so the point may be raised
      Optional<DroneSnapshot> drone = now.drones().stream().filter(d -> d.id().equals(id))
          .findFirst();
      Vector3D to = drone.map(DroneSnapshot::target).orElse(target);
      // a drone on a mission takes the point as a detour and then goes back to its mission
      String then = drone.filter(d -> !d.missionStep().isEmpty()).isPresent()
          ? ", then back to its mission" : "";
      toasts.show(String.format(Locale.ROOT, "%s sent to (%.0f, %.0f, %.0f)%s", id, to.x(),
          to.y(), to.z(), then), StatusLines.colourOf(FlightEvent.Kind.ORDERED));
      show(now);
    } else {
      toasts.show(id + " cannot be sent: it is not flying, or it is a plane that is landing",
          WARNING);
    }
  }

  /**
   * Pops up the events that just happened, as loudly as {@link EventAlerts} says: the ones that
   * matter get a banner too. Events from a jump or a reset are not shown, and a collision is told
   * by its crash.
   */
  private void toastNewEvents(WorldSnapshot snapshot) {
    List<FlightEvent> events = snapshot.events();
    if (events.size() < eventsSeen) {
      eventsSeen = events.size(); // the run went back
      return;
    }
    for (FlightEvent event : events.subList(eventsSeen, events.size())) {
      boolean recent = snapshot.time() - event.time() < TOAST_AGE;
      EventAlerts.Alert alert = EventAlerts.of(event);
      if (!recent || alert.level() == EventAlerts.Level.QUIET) {
        continue;
      }
      boolean loud = alert.level() == EventAlerts.Level.ALERT;
      toasts.show(loud ? alert.headline() + " — " + alert.detail() : alert.detail(),
          alert.colour(), loud);
      if (loud) {
        banner.show(alert);
        lookAt(event.droneId());
      }
    }
    eventsSeen = events.size();
  }

  /** The keyboard shortcuts of the whole window. */
  private void shortcut(KeyEvent e) {
    if (e.getTarget() instanceof TextInputControl) {
      return; // typing in a field
    }
    KeyCode key = e.getCode();
    boolean handled = true;
    switch (key) {
      case SPACE -> togglePause();
      case S -> show(hover.stepOnce());
      case R -> restart();
      case LEFT -> seek(Math.max(0, latest.time() - (e.isShiftDown() ? 10 : 1)));
      case RIGHT -> seek(Math.min(furthest, latest.time() + (e.isShiftDown() ? 10 : 1)));
      case HOME -> seek(0);
      case END -> seek(furthest);
      case F -> {
        boolean on = !follow.isSelected() && selection.get() != null;
        follow.setSelected(on);
        world3d.setFollowing(on);
      }
      case O -> {
        world3d.overview();
        follow.setSelected(false);
      }
      case V -> (show3d.isSelected() ? show2d : show3d).setSelected(true);
      case P -> world3d.setPixelated(!world3d.isPixelated());
      case H -> help.toggle();
      case TAB -> selectNext(e.isShiftDown() ? -1 : 1);
      case PLUS, EQUALS, ADD -> changeSpeed(1);
      case MINUS, SUBTRACT -> changeSpeed(-1);
      case ESCAPE -> {
        if (help.showing()) {
          help.hide();
        } else if (card.showing()) {
          card.hide();
        } else {
          selection.set(null);
        }
      }
      default -> handled = key.isDigitKey() && selectNumber(key);
    }
    if (handled) {
      e.consume();
    }
  }

  private void selectNext(int direction) {
    List<String> ids = latest.drones().stream().map(d -> d.id()).toList();
    if (ids.isEmpty()) {
      return;
    }
    int at = ids.indexOf(selection.get());
    int next = at < 0 ? (direction > 0 ? 0 : ids.size() - 1)
        : Math.floorMod(at + direction, ids.size());
    selection.set(ids.get(next));
  }

  private boolean selectNumber(KeyCode key) {
    String name = key.getName();
    int n = Character.getNumericValue(name.charAt(name.length() - 1));
    if (n < 1 || n > latest.drones().size()) {
      return false;
    }
    selection.set(latest.drones().get(n - 1).id());
    return true;
  }

  private void changeSpeed(int direction) {
    List<javafx.scene.control.Toggle> all = speeds.getToggles();
    int at = all.indexOf(speeds.getSelectedToggle());
    int next = Math.max(0, Math.min(all.size() - 1, at + direction));
    all.get(next).setSelected(true);
    toasts.show("Speed " + formatSpeed(SPEED_STEPS.get(next)), "#38BDF8");
  }

  /**
   * Turns the 3D camera to the drone a loud event happened to: a followed camera switches to it,
   * a free one swings over to it.
   */
  private void lookAt(String droneId) {
    if (droneId == null || droneId.isEmpty()) {
      return;
    }
    if (world3d.isFollowing()) {
      selection.set(droneId);
    } else {
      world3d.focusOn(droneId);
    }
  }

  /** Follows the drone of a run that has just one, so a single-drone demonstration stays close. */
  private void followIfAlone(WorldSnapshot start) {
    if (start.drones().size() == 1) {
      follow(start.drones().get(0).id());
    }
  }

  /** Selects a drone and keeps the 3D camera on it. */
  private void follow(String droneId) {
    selection.set(droneId);
    follow.setSelected(true);
    world3d.setFollowing(true);
    show3d.setSelected(true);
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
    WorldSnapshot now = hover.snapshot();
    card.show(hover.report(), MissionSummary.of(now,
        demonstration.steps().stream().map(Demonstration.Step::text).toList(),
        demonstration.progress(now)));
    show(now);
  }

  /** Starts the run again from the beginning and lets it play. */
  private void replay() {
    restart();
    if (hover.snapshot().paused()) {
      hover.togglePause();
    }
    show(hover.snapshot());
  }

  /**
   * Runs the same run again from the start: the same drones, wind and the user's orders, so it
   * plays exactly as before. Picking a demonstration again starts afresh without the orders.
   */
  private void restart() {
    show(hover.rerun());
  }

  /** Starts the demonstration the user picked, with its own seed and wind. */
  private void pickDemonstration(Demonstration picked) {
    demonstration = picked;
    fleet = FleetEdits.NONE; // drones added to the last demonstration do not carry over
    scenario.show(picked.seed(), picked.wind());
    returnHome = ReturnHome.isOn(picked.factory(picked.seed(), picked.wind()));
    scenario.showReturnHome(returnHome);
    parcel = usualParcel(picked);
    showParcel();
    selection.set(null);
    world3d.setFollowing(false);
    follow.setSelected(false);
    startRun(picked.seed(), picked.wind());
    followIfAlone(latest);
    toasts.show("Demonstration: " + picked.title(), "#FFCD75");
  }

  /** Switches the return-home policy and starts the run again with it. */
  private void switchReturnHome(boolean on) {
    returnHome = on;
    startRun(runSeed, runWind);
    toasts.show(on ? "Return home on: a drone low on battery flies home"
        : "Return home off: a drone flies on until its battery runs flat", "#38BDF8");
  }

  /** The usual weight of a demonstration's parcel, in kg, or 0 if it has none. */
  private static double usualParcel(Demonstration demo) {
    return demo.parcel().map(Demonstration.Parcel::usual).orElse(0.0);
  }

  /** Shows the parcel's weight on the run settings card, or hides it if there is no parcel. */
  private void showParcel() {
    demonstration.parcel().ifPresentOrElse(p -> scenario.showParcel(parcel, p.heaviest()),
        scenario::hideParcel);
  }

  /** Weighs the delivery's parcel differently and starts the run again with it. */
  private void weighParcel(double kg) {
    parcel = kg;
    startRun(runSeed, runWind);
    double most = demonstration.parcel().map(Demonstration.Parcel::heaviest).orElse(kg);
    toasts.show(String.format(Locale.ROOT, kg > most ? "Parcel %.1f kg: too heavy to fly with"
        : "Parcel %.1f kg: new run", kg), "#38BDF8");
  }

  /** Starts a new run of the current demonstration with another seed or wind. */
  private void newRun(long seed, Wind wind) {
    startRun(seed, wind);
    toasts.show(String.format(Locale.ROOT, "New run: seed %d, wind %s", seed, wind.describe()),
        "#38BDF8");
  }

  /** Starts the current demonstration from the beginning, with the user's drones. */
  private void startRun(long seed, Wind wind) {
    runSeed = seed;
    runWind = wind;
    WorldSnapshot start = hover.load(
        ReturnHome.set(fleet.apply(demonstration.factory(seed, wind, parcel)), returnHome));
    furthest = 0;
    knownEvents = List.of();
    eventsSeen = 0;
    banner.clear();
    show(start);
  }

  /**
   * Adds a drone the user asked for, with the next free id, and starts the run again.
   *
   * @param asked the drone, whose id is replaced
   * @return why it cannot be added, or an empty string if it was
   */
  private String addDrone(FleetEdits.Added asked) {
    FleetEdits.Added drone = asked.withId(fleet.nextId(latest));
    String problem = fleet.problem(drone, latest);
    if (!problem.isEmpty()) {
      return problem;
    }
    fleet = fleet.add(drone);
    startRun(runSeed, runWind);
    selection.set(drone.id());
    toasts.show(drone.id() + " added: the run starts again", "#38BDF8");
    return "";
  }

  /** Takes a drone away and starts the run again without it. */
  private void removeDrone(String id) {
    fleet = fleet.remove(id);
    selection.set(null);
    startRun(runSeed, runWind);
    toasts.show(id + " removed: the run starts again", "#38BDF8");
  }

  /** Jumps to a moment of the run, replaying it exactly. */
  private void seek(double time) {
    show(hover.seek(time));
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
    clock.setText(String.format(Locale.ROOT, "%7.2f s", snapshot.time()));
    play.setGraphic(Icons.of(snapshot.paused() ? Icons.PLAY : Icons.PAUSE));
    status.setText(snapshot.paused() ? "PAUSED" : "LIVE");
    status.getStyleClass().removeAll("live", "paused");
    status.getStyleClass().add(snapshot.paused() ? "paused" : "live");
    toastNewEvents(snapshot);
    if (snapshot.time() >= furthest) {
      furthest = snapshot.time();
      knownEvents = snapshot.events();
    } else if (!knownEvents.isEmpty() && !snapshot.events().isEmpty()
        && !knownEvents.containsAll(snapshot.events())) {
      knownEvents = snapshot.events(); // a new order changed what happens from here
      furthest = snapshot.time();
    }
    timeline.update(snapshot.time(), furthest, knownEvents);
    world3d.update(snapshot);
    top.update(snapshot);
    side.update(snapshot);
    panel.update(snapshot);
    if (!reported && !card.showing()
        && (snapshot.time() >= setup.reportAt() && !Demonstrations.handFlown(demonstration)
            || hover.report().finished()
            || demonstration.outcomeReached(snapshot))) {
      reported = true;
      showReport();
    }
    // the outcome card pauses the run, so time stops: take the pictures then if not yet taken
    if (setup.screenshot() != null && !shooting
        && (snapshot.time() >= setup.screenshotAt() || reported)) {
      shooting = true;
      takeScreenshots();
    }
  }

  private void takeScreenshots() {
    Path base = setup.screenshot();
    String name = base.getFileName().toString().replaceFirst("\\.png$", "");
    Path dir = base.toAbsolutePath().getParent();
    Runnable close = () -> stage.getOnCloseRequest().handle(null);
    after(0.8, () -> {
      if (!save(dir.resolve(name + "-3d.png"))) {
        close.run();
        return;
      }
      show2d.setSelected(true);
      after(0.8, () -> {
        save(dir.resolve(name + "-2d.png"));
        close.run();
      });
    });
  }

  private static void after(double seconds, Runnable action) {
    PauseTransition wait = new PauseTransition(Duration.seconds(seconds));
    wait.setOnFinished(e -> action.run());
    wait.play();
  }

  /** Saves a picture of the window, creating its folder; says so and returns false if it can't. */
  private boolean save(Path file) {
    WritableImage image = stage.getScene().snapshot(null);
    int w = (int) image.getWidth();
    int h = (int) image.getHeight();
    int[] pixels = new int[w * h];
    image.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), pixels, 0,
        w);
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    out.setRGB(0, 0, w, h, pixels, 0, w);
    try {
      Files.createDirectories(file.getParent());
      if (!ImageIO.write(out, "png", file.toFile())) {
        throw new IOException("no PNG writer");
      }
      System.out.println("Saved " + file);
      return true;
    } catch (IOException | RuntimeException e) {
      System.err.println("Could not save " + file + ": " + e.getMessage());
      return false;
    }
  }
}
