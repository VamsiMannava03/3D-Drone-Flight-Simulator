package dronesimulation.view.fx;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.BiConsumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The scenario controls: how strong the wind is and the seed of its gusts. Changing either
 * starts a new run of the chosen demonstration with them, so the same seed and wind always give
 * the same flight. The seed only picks the pattern of the gusts, and calm air has none, so the
 * seed is greyed out in calm air, with a note saying why.
 */
final class ScenarioCard extends VBox {

  /**
   * A wind preset.
   *
   * @param name what the button says
   * @param speed the steady wind speed, in m/s
   */
  record Wind(String name, double speed) {
  }

  /** The wind presets, calm to storm. */
  static final List<Wind> WINDS = List.of(new Wind("Calm", 0), new Wind("Light", Math.hypot(2, 1)),
      new Wind("Breezy", 5), new Wind("Strong", 8), new Wind("Storm", 12));

  private final TextField seedField = new TextField();
  private final ToggleGroup winds = new ToggleGroup();
  private final BiConsumer<Long, Double> onApply;
  private final Label summary = new Label();
  private final Button dice = new Button(null, Icons.of(Icons.DICE));
  private final Label seedNote = new Label();
  private long seed;
  private double wind;
  private boolean quiet;

  /**
   * Creates the controls.
   *
   * @param seed the seed of the run now
   * @param wind the wind speed of the run now, in m/s
   * @param onApply called with a new seed and wind speed to start a run with them
   */
  ScenarioCard(long seed, double wind, BiConsumer<Long, Double> onApply) {
    super(8);
    this.seed = seed;
    this.wind = wind;
    this.onApply = onApply;
    getStyleClass().add("card");

    HBox windRow = new HBox(2);
    windRow.getStyleClass().add("segmented-bar");
    for (Wind preset : WINDS) {
      ToggleButton choice = new ToggleButton(preset.name());
      choice.setUserData(preset.speed());
      choice.setToggleGroup(winds);
      choice.getStyleClass().add("wind-choice");
      choice.setTooltip(new Tooltip(String.format(Locale.ROOT, "%.1f m/s steady wind, gusts"
          + " grow with it", preset.speed())));
      choice.setSelected(Math.abs(preset.speed() - wind) < 1e-9);
      HBox.setHgrow(choice, Priority.ALWAYS);
      choice.setMaxWidth(Double.MAX_VALUE);
      windRow.getChildren().add(choice);
    }
    winds.selectedToggleProperty().addListener((seen, was, now) -> {
      if (now == null) {
        if (was != null) {
          was.setSelected(true); // a wind is always chosen
        }
        return;
      }
      this.wind = (Double) now.getUserData();
      if (!quiet) {
        apply();
      }
    });

    seedField.setText(Long.toString(seed));
    seedField.setPrefColumnCount(7);
    seedField.setTooltip(new Tooltip("The seed of the gusts: the same seed gives the same flight"));
    seedField.setOnAction(e -> readSeed());
    seedField.focusedProperty().addListener((seen, was, focused) -> {
      if (!focused) {
        readSeed();
      }
    });
    dice.getStyleClass().addAll("icon-button", "ghost");
    dice.setTooltip(new Tooltip("Try a random seed"));
    // Not part of the simulation: this only picks a seed, which is then shown and used for the
    // run, so the run itself still comes from a seeded generator and can be repeated.
    Random random = new Random();
    dice.setOnAction(e -> {
      this.seed = random.nextInt(1000);
      seedField.setText(Long.toString(this.seed));
      apply();
    });
    Label seedName = new Label("Seed");
    seedName.getStyleClass().add("muted");
    Region gap = new Region();
    HBox.setHgrow(gap, Priority.ALWAYS);
    summary.getStyleClass().addAll("tiny", "mono");
    HBox seedRow = new HBox(8, seedName, seedField, dice, gap, summary);
    seedRow.setAlignment(Pos.CENTER_LEFT);
    Label windName = new Label("Wind");
    windName.getStyleClass().add("muted");
    seedNote.getStyleClass().add("tiny");
    seedNote.setWrapText(true);
    seedNote.setMaxWidth(Double.MAX_VALUE);
    seedNote.setMinHeight(Region.USE_PREF_SIZE); // wrap onto more lines instead of cutting off
    getChildren().addAll(windName, windRow, seedRow, seedNote);
    showSummary();
  }

  /**
   * Shows another seed and wind, such as a demonstration's own, without starting a run.
   *
   * @param newSeed the seed
   * @param newWind the wind speed, in m/s
   */
  void show(long newSeed, double newWind) {
    quiet = true;
    try {
      seed = newSeed;
      wind = newWind;
      seedField.setText(Long.toString(newSeed));
      winds.getToggles().forEach(t -> {
        if (Math.abs((Double) t.getUserData() - newWind) < 1e-9) {
          t.setSelected(true);
        }
      });
      showSummary();
    } finally {
      quiet = false;
    }
  }

  private void readSeed() {
    try {
      long typed = Long.parseLong(seedField.getText().strip());
      if (typed != seed) {
        seed = typed;
        apply();
      }
    } catch (NumberFormatException e) {
      seedField.setText(Long.toString(seed)); // not a number: put the old seed back
    }
  }

  private void apply() {
    showSummary();
    onApply.accept(seed, wind);
  }

  private void showSummary() {
    summary.setText(String.format(Locale.ROOT, "%.1f m/s", wind));
    boolean calm = wind == 0;
    seedField.setDisable(calm);
    dice.setDisable(calm);
    seedNote.setText(seedNote(wind));
  }

  /**
   * Says what the seed does at a wind speed.
   *
   * @param wind the steady wind speed, in m/s
   * @return the note under the seed
   */
  static String seedNote(double wind) {
    if (wind == 0) {
      return "The seed sets the pattern of the gusts, and calm air has none: pick a wind to use"
          + " it.";
    }
    return "The seed sets the pattern of the gusts: a new seed gives a different flight, the same"
        + " seed the same flight.";
  }
}
