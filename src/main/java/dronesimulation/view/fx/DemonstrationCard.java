package dronesimulation.view.fx;

import dronesimulation.controller.Demonstration;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The demonstration picker at the top of the side panel: choose a ready-made scenario, read
 * what it is for, and watch its steps tick off as they happen until the outcome is reached.
 * Steps that are suggestions to try are marked as such and never tick.
 */
final class DemonstrationCard extends VBox {

  private static final PseudoClass DONE = PseudoClass.getPseudoClass("done");
  private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
  private static final PseudoClass SUGGESTION = PseudoClass.getPseudoClass("suggestion");

  private final ComboBox<Demonstration> picker = new ComboBox<>();
  private final Label purpose = new Label();
  private final VBox steps = new VBox(4);
  private final Label outcome = new Label();
  private final Label outcomeName = new Label("EXPECTED OUTCOME");
  private final List<HBox> stepRows = new ArrayList<>();
  private Demonstration shown;
  private List<Boolean> lastProgress = List.of();

  /**
   * Creates the card.
   *
   * @param demonstrations the demonstrations to choose from, in order
   * @param first the one the window starts with
   * @param onPick called with a demonstration when the user picks it
   */
  DemonstrationCard(List<Demonstration> demonstrations, Demonstration first,
      Consumer<Demonstration> onPick) {
    super(8);
    Objects.requireNonNull(onPick, "onPick");
    getStyleClass().addAll("card", "demo-card");
    picker.getItems().setAll(demonstrations);
    picker.setMaxWidth(Double.MAX_VALUE);
    picker.setCellFactory(list -> new DemoCell(demonstrations));
    picker.setButtonCell(new DemoCell(demonstrations));
    picker.getSelectionModel().select(first);
    picker.setOnAction(e -> {
      Demonstration picked = picker.getValue();
      if (picked != null && picked != shown) {
        show(picked);
        onPick.accept(picked);
      }
    });
    wrap(purpose);
    purpose.getStyleClass().add("demo-purpose");
    Label stepsName = new Label("STEPS");
    stepsName.getStyleClass().add("demo-section");
    outcomeName.getStyleClass().add("demo-section");
    wrap(outcome);
    outcome.getStyleClass().add("demo-outcome");
    getChildren().addAll(picker, purpose, stepsName, steps, outcomeName, outcome);
    show(first);
  }

  /** Shows a demonstration's purpose, steps and outcome, with no step done yet. */
  private void show(Demonstration demo) {
    shown = demo;
    lastProgress = List.of();
    purpose.setText(demo.purpose());
    outcome.setText(demo.outcome());
    stepRows.clear();
    steps.getChildren().clear();
    for (int i = 0; i < demo.steps().size(); i++) {
      Demonstration.Step step = demo.steps().get(i);
      Label box = new Label(step.checkable() ? Integer.toString(i + 1) : "?");
      box.getStyleClass().add("step-box");

      Label text = new Label(step.text());
      wrap(text);
      text.getStyleClass().add("step-text");
      HBox.setHgrow(text, Priority.ALWAYS);
      HBox row = new HBox(8, box, text);
      row.setAlignment(Pos.TOP_LEFT);
      row.getStyleClass().add("step-row");
      row.pseudoClassStateChanged(SUGGESTION, !step.checkable());
      stepRows.add(row);
      steps.getChildren().add(row);
    }
    mark(demo.progress(new WorldSnapshot(0, 0, true, 1, List.of(), List.of())));
  }

  /**
   * Lets a label wrap onto as many lines as it needs. In a scrolling panel a label otherwise
   * keeps one line and cuts its text short.
   */
  private static void wrap(Label label) {
    label.setWrapText(true);
    label.setMaxWidth(Double.MAX_VALUE);
    label.setMinHeight(Region.USE_PREF_SIZE);
  }

  /**
   * Ticks off the steps that have happened in the latest snapshot.
   *
   * @param snapshot the snapshot
   */
  void update(WorldSnapshot snapshot) {
    mark(shown.progress(snapshot));
  }

  private void mark(List<Boolean> progress) {
    if (progress.equals(lastProgress)) {
      return;
    }
    lastProgress = progress;
    boolean currentFound = false;
    for (int i = 0; i < progress.size(); i++) {
      Boolean done = progress.get(i);
      HBox row = stepRows.get(i);
      boolean isDone = Boolean.TRUE.equals(done);
      boolean isCurrent = !currentFound && Boolean.FALSE.equals(done);
      currentFound |= isCurrent;
      row.pseudoClassStateChanged(DONE, isDone);
      row.pseudoClassStateChanged(CURRENT, isCurrent);
      ((Label) row.getChildren().get(0)).setText(isDone ? "OK"
          : done == null ? "?" : Integer.toString(i + 1));
    }
    // a demonstration with no step to check, such as free flight, never reaches it by itself
    boolean reached = Demonstration.outcomeReached(progress);
    outcomeName.setText(reached ? "OUTCOME REACHED" : "EXPECTED OUTCOME");
    outcomeName.pseudoClassStateChanged(DONE, reached);
  }

  /** Shows a demonstration in the picker as its number and title. */
  private static final class DemoCell extends ListCell<Demonstration> {
    private final List<Demonstration> all;

    DemoCell(List<Demonstration> all) {
      this.all = all;
    }

    @Override
    protected void updateItem(Demonstration demo, boolean empty) {
      super.updateItem(demo, empty);
      setText(empty || demo == null ? null : (all.indexOf(demo) + 1) + ". " + demo.title());
    }
  }
}
