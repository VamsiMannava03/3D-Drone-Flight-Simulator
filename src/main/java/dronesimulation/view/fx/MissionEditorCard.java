package dronesimulation.view.fx;

import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.missions.MissionFile;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionStep;
import dronesimulation.model.missions.MissionValidator.Problem;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.MissionDraft;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * The mission editor in the side panel (FR10, FR11): builds a mission for the selected drone step
 * by step, flags the steps that drone cannot fly, saves and loads mission files, and flies it.
 * The steps live in a {@link MissionDraft}; this card only shows them and passes the user's
 * clicks on.
 *
 * <p>It says whether the drone is in the air or on the ground and starts the step list on the
 * step that fits (a goto for a flying drone, a take-off for a parked one), says in plain words
 * why a step cannot be flown, and accepts numbers separated by commas as well as spaces.
 */
final class MissionEditorCard extends VBox {

  /**
   * What the card asks the simulation for.
   *
   * @param check finds the steps a drone cannot fly, given its id and the plan
   * @param fly gives a drone the plan to fly; throws {@link IllegalArgumentException} with the
   *     reason if it cannot
   */
  record Actions(BiFunction<String, MissionPlan, List<Problem>> check,
      BiConsumer<String, MissionPlan> fly) {

    Actions {
      Objects.requireNonNull(check, "check");
      Objects.requireNonNull(fly, "fly");
    }
  }

  private final DroneSelection selection;
  private final Actions actions;
  private final MissionDraft draft = new MissionDraft();
  private final Label target = new Label();
  private final VBox rows = new VBox(2);
  private final ChoiceBox<String> kind = new ChoiceBox<>();
  private final TextField numbers = new TextField();
  private final Button fly = new Button("Fly");
  private final Label message = new Label();
  /** Says why Fly is off, when it is. */
  private final Label status = new Label();
  private List<Problem> problems = List.of();
  /** The selected drone's state in the latest snapshot, or {@code null} if it is not known. */
  private String state;
  private WorldSnapshot latest;

  /**
   * Creates the card.
   *
   * @param selection the selected drone, whose mission is edited
   * @param actions how to check and fly a mission
   */
  MissionEditorCard(DroneSelection selection, Actions actions) {
    super(6);
    this.selection = Objects.requireNonNull(selection, "selection");
    this.actions = Objects.requireNonNull(actions, "actions");
    getStyleClass().add("card");
    target.getStyleClass().add("muted");
    wrap(target);
    message.getStyleClass().add("tiny");
    wrap(message);
    status.getStyleClass().addAll("tiny", "crash-text");
    wrap(status);

    kind.getItems().setAll(MissionDraft.KINDS);
    kind.valueProperty().addListener((seen, was, now) -> showHint(now));
    kind.setValue(MissionDraft.KINDS.get(0));
    numbers.setPrefColumnCount(8);
    numbers.setTooltip(new Tooltip("Numbers separated by spaces or commas, e.g. 10, -5, 15"));
    numbers.setOnAction(e -> addStep());
    HBox.setHgrow(numbers, Priority.ALWAYS);
    Button add = new Button("Add");
    add.setTooltip(new Tooltip("Add the step at the end (Enter)"));
    add.setOnAction(e -> addStep());
    HBox addRow = new HBox(6, kind, numbers, add);
    addRow.setAlignment(Pos.CENTER_LEFT);

    Button load = small("Load", "Load a mission file", this::load);
    Button save = small("Save", "Save the mission to a file", this::save);
    Button clear = small("Clear", "Remove every step", draft::clear);
    fly.getStyleClass().add("primary");
    fly.setTooltip(new Tooltip("Give the mission to the selected drone"));
    fly.setOnAction(e -> flyIt());
    Region gap = new Region();
    HBox.setHgrow(gap, Priority.ALWAYS);
    HBox fileRow = new HBox(6, load, save, clear, gap, fly);
    fileRow.setAlignment(Pos.CENTER_LEFT);

    getChildren().addAll(target, rows, addRow, fileRow, status, message);
    draft.onChange(this::recheck);
    selection.onChange(id -> recheck());
    recheck();
  }

  /**
   * Checks the mission again against the selected drone, as it is now; call once a frame.
   *
   * @param snapshot the latest snapshot, for the drone's state
   */
  void refresh(WorldSnapshot snapshot) {
    latest = snapshot;
    String now = stateOf(selection.get());
    if (!Objects.equals(now, state)) {
      state = now;
      showTarget();
    }
    refresh();
  }

  /** Checks the mission again against the selected drone, as it is now. */
  void refresh() {
    List<Problem> now = check();
    if (!now.equals(problems)) {
      problems = now;
      showSteps();
    }
  }

  private void recheck() {
    state = stateOf(selection.get());
    showTarget();
    problems = check();
    showSteps();
  }

  /** Names the drone and says how its mission must start, and picks that step if none yet. */
  private void showTarget() {
    String id = selection.get();
    if (id == null) {
      target.setText("Pick a drone (click it, or its card) to plan its mission");
      return;
    }
    String advice = advice(state);
    target.setText("Mission for " + id + (advice.isEmpty() ? "" : ": " + advice));
    if (draft.isEmpty() && state != null) {
      kind.setValue(airborne(state) ? "goto" : "takeoff");
    }
  }

  private String stateOf(String id) {
    if (id == null || latest == null) {
      return null;
    }
    return latest.drones().stream().filter(d -> d.id().equals(id)).findFirst()
        .map(d -> d.crashed() ? "CRASHED" : d.state()).orElse(null);
  }

  private static boolean airborne(String state) {
    return !("LANDED".equals(state) || "IDLE".equals(state) || "CRASHED".equals(state));
  }

  /**
   * What the user needs to know about a drone in this state before planning its mission.
   *
   * @param state the drone's state, or {@code null} if not known
   * @return a short piece of advice, or an empty string
   */
  static String advice(String state) {
    if (state == null) {
      return "";
    }
    return switch (state) {
      case "CRASHED" -> "it has crashed and cannot fly";
      case "LANDING" -> "it is landing; wait until it is down";
      case "LANDED", "IDLE" -> "on the ground, so start with takeoff";
      default -> "in the air, so start with goto (no takeoff)";
    };
  }

  /**
   * Puts a problem the validator found into plain words for the user.
   *
   * @param message the validator's message
   * @return what to tell the user
   */
  static String explain(String message) {
    if (message.endsWith("already in the air")) {
      return "Already in the air: remove this takeoff and start with a goto";
    }
    if (message.endsWith("must take off first")) {
      return "On the ground here: add a takeoff before this step";
    }
    if (message.endsWith("no payload to drop")) {
      return "This drone carries no payload, so there is nothing to drop";
    }
    return message;
  }

  /**
   * Reads the numbers the user typed, allowing commas, semicolons and brackets between them.
   *
   * @param typed what the user typed
   * @return the numbers separated by single spaces
   */
  static String numbersOf(String typed) {
    return typed.replaceAll("[,;()\\[\\]]", " ").strip().replaceAll("\\s+", " ");
  }

  private List<Problem> check() {
    String id = selection.get();
    if (id == null || draft.isEmpty()) {
      return List.of();
    }
    try {
      return actions.check().apply(id, draft.toPlan());
    } catch (IllegalArgumentException gone) { // the drone is not in this run
      return List.of(new Problem(0, gone.getMessage()));
    }
  }

  private void showSteps() {
    rows.getChildren().clear();
    List<MissionStep> steps = draft.steps();
    if (steps.isEmpty()) {
      Label none = new Label("No steps yet: pick one below and add it");
      none.getStyleClass().add("tiny");
      rows.getChildren().add(none);
    }
    for (int i = 0; i < steps.size(); i++) {
      rows.getChildren().add(row(i, steps.get(i)));
      for (Problem problem : problems) {
        if (problem.index() == i) {
          Label flag = new Label("  " + explain(problem.message()));
          flag.getStyleClass().addAll("tiny", "crash-text");
          wrap(flag);
          rows.getChildren().add(flag);
        }
      }
    }
    fly.setDisable(selection.get() == null || steps.isEmpty() || !problems.isEmpty());
    String why = whyNoFly(selection.get(), steps.size(), problems.size());
    status.setText(why);
    status.setManaged(!why.isEmpty());
    status.setVisible(!why.isEmpty());
  }

  /**
   * Says why the Fly button is off, in plain words.
   *
   * @param drone the selected drone, or {@code null}
   * @param steps how many steps the mission has
   * @param problems how many steps the drone cannot fly
   * @return the reason, or an empty string if Fly is on (or there are no steps yet)
   */
  static String whyNoFly(String drone, int steps, int problems) {
    if (steps == 0) {
      return "";
    }
    if (drone == null) {
      return "Fly is off: pick the drone to fly this mission (click it, or its card)";
    }
    if (problems > 0) {
      return "Fly is off: " + drone + " cannot fly the " + (problems == 1 ? "step" : "steps")
          + " marked in red. Change them, or pick another drone: the steps stay.";
    }
    return "";
  }

  /** Lets a label wrap onto more lines instead of cutting its text off with dots. */
  private static void wrap(Label label) {
    label.setWrapText(true);
    label.setMaxWidth(Double.MAX_VALUE);
    label.setMinHeight(Region.USE_PREF_SIZE);
  }

  private HBox row(int index, MissionStep step) {
    Label text = new Label((index + 1) + ". " + MissionDraft.describe(step));
    text.getStyleClass().add("mono");
    Region gap = new Region();
    HBox.setHgrow(gap, Priority.ALWAYS);
    HBox row = new HBox(2, text, gap, icon(Icons.UP, "Move up", () -> draft.moveUp(index)),
        icon(Icons.DOWN, "Move down", () -> draft.moveDown(index)),
        icon(Icons.CROSS, "Remove", () -> draft.remove(index)));
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  private void addStep() {
    try {
      draft.add(kind.getValue(), numbersOf(numbers.getText()));
      numbers.clear();
      say("");
    } catch (IllegalArgumentException wrong) {
      say(wrong.getMessage());
    }
  }

  private void showHint(String chosen) {
    String hint = MissionDraft.hint(chosen);
    numbers.setPromptText(hint);
    numbers.setDisable(hint.isEmpty());
    if (hint.isEmpty()) {
      numbers.clear();
    }
  }

  private void flyIt() {
    String id = selection.get();
    try {
      actions.fly().accept(id, draft.toPlan());
      say(id + " is flying the mission");
    } catch (IllegalArgumentException | IllegalStateException refused) {
      say(refused.getMessage());
    }
  }

  private void load() {
    File file = chooser().showOpenDialog(getScene().getWindow());
    if (file == null) {
      return;
    }
    try {
      draft.load(MissionFile.load(file.toPath()));
      say("Loaded " + file.getName());
    } catch (IOException | IllegalArgumentException e) {
      say("Could not load " + file.getName() + ": " + e.getMessage());
    }
  }

  private void save() {
    if (draft.isEmpty()) {
      say("Add a step before saving");
      return;
    }
    File file = chooser().showSaveDialog(getScene().getWindow());
    if (file == null) {
      return;
    }
    try {
      MissionFile.save(draft.toPlan(), file.toPath());
      say("Saved " + file.getName());
    } catch (IOException | IllegalArgumentException e) {
      say("Could not save " + file.getName() + ": " + e.getMessage());
    }
  }

  private static FileChooser chooser() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Mission file");
    chooser.getExtensionFilters().addAll(
        new FileChooser.ExtensionFilter("Mission files", "*.mission", "*.txt"),
        new FileChooser.ExtensionFilter("All files", "*.*"));
    return chooser;
  }

  private void say(String text) {
    message.setText(text);
  }

  private static Button small(String text, String tip, Runnable action) {
    Button button = new Button(text);
    button.getStyleClass().add("ghost");
    button.setTooltip(new Tooltip(tip));
    button.setOnAction(e -> action.run());
    return button;
  }

  private static Button icon(String path, String tip, Runnable action) {
    Button button = new Button(null, Icons.of(path));
    button.getStyleClass().addAll("icon-button", "ghost");
    button.setTooltip(new Tooltip(tip));
    button.setOnAction(e -> action.run());
    return button;
  }
}
