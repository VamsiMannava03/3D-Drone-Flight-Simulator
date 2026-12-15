package dronesimulation.view.fx;

import dronesimulation.controller.Demonstrations;
import dronesimulation.controller.Wind;
import dronesimulation.model.physics.Compass;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * The scenario controls: the wind (its speed, where it comes from and how gusty it is) and the
 * seed of its gusts. Changing any of them starts a new run of the chosen demonstration with
 * them, so the same seed and wind always give the same flight. The seed only picks the pattern
 * of the gusts, so it is greyed out when there are none, with a note saying why. A switch turns
 * the return-home policy on or off (FR16), which also starts a new run.
 */
final class ScenarioCard extends VBox {

  /**
   * A wind speed preset.
   *
   * @param name what the button says
   * @param speed the steady wind speed, in m/s
   */
  /** The parcel slider's step, in kg. */
  static final double PARCEL_STEP = 0.1;

  record Preset(String name, double speed) {
  }

  /** The wind speed presets, calm to storm. */
  static final List<Preset> SPEEDS = List.of(new Preset("Calm", 0),
      new Preset("Light", Math.hypot(2, 1)), new Preset("Breezy", 5), new Preset("Strong", 8),
      new Preset("Storm", 12));

  private final TextField seedField = new TextField();
  private final ToggleGroup speeds = new ToggleGroup();
  private final ToggleGroup gustChoices = new ToggleGroup();
  private final ChoiceBox<Compass> from = new ChoiceBox<>();
  private final BiConsumer<Long, Wind> onApply;
  private final Label summary = new Label();
  private final Button dice = new Button(null, Icons.of(Icons.DICE));
  private final Label seedNote = new Label();
  private final CheckBox returnHome = new CheckBox("Return home on low battery");
  private Consumer<Boolean> onReturnHome = on -> { };
  private final Slider parcelSlider = new Slider(PARCEL_STEP, Demonstrations.MAX_PARCEL,
      Demonstrations.PARCEL);
  private final Label parcelValue = new Label();
  private final Label parcelNote = new Label();
  private final VBox parcelBox = new VBox(4);
  private Consumer<Double> onParcel = kg -> { };
  private double parcel;
  private double heaviest = Double.MAX_VALUE;
  private long seed;
  private Wind wind;
  private boolean quiet;

  /**
   * Creates the controls.
   *
   * @param seed the seed of the run now
   * @param wind the wind of the run now
   * @param onApply called with a new seed and wind to start a run with them
   */
  ScenarioCard(long seed, Wind wind, BiConsumer<Long, Wind> onApply) {
    super(8);
    this.seed = seed;
    this.wind = wind;
    this.onApply = onApply;
    getStyleClass().add("card");

    HBox speedRow = segmented(speeds, SPEEDS, Preset::name, Preset::speed,
        p -> String.format(Locale.ROOT, "%.1f m/s steady wind", p.speed()));
    HBox gustRow = segmented(gustChoices, List.of(Wind.Gusts.values()),
        g -> capitalised(g.label()), g -> g,
        g -> g == Wind.Gusts.NONE ? "A steady wind, with no gusts"
            : String.format(Locale.ROOT, "Random gusts of about %.2f m/s sideways",
                g.horizontal()));

    from.getItems().addAll(Compass.values());
    from.setConverter(new StringConverter<>() {
      @Override
      public String toString(Compass direction) {
        return direction == null ? "" : capitalised(Wind.directionName(direction));
      }

      @Override
      public Compass fromString(String text) {
        return Wind.direction(text);
      }
    });
    from.setTooltip(new Tooltip("Where the wind comes from: a west wind blows toward the east"));
    from.valueProperty().addListener((seen, was, now) -> {
      if (now != null && now != this.wind.from()) {
        this.wind = this.wind.withFrom(now);
        if (!quiet) {
          apply();
        }
      }
    });
    Label fromName = new Label("From");
    fromName.getStyleClass().add("muted");
    HBox fromRow = new HBox(8, fromName, from);
    fromRow.setAlignment(Pos.CENTER_LEFT);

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
    Label gustName = new Label("Gusts");
    gustName.getStyleClass().add("muted");
    seedNote.getStyleClass().add("tiny");
    seedNote.setWrapText(true);
    seedNote.setMaxWidth(Double.MAX_VALUE);
    seedNote.setMinHeight(Region.USE_PREF_SIZE); // wrap onto more lines instead of cutting off
    returnHome.setTooltip(new Tooltip("On: a drone on a mission whose battery falls below 20 %"
        + " abandons the mission and flies home by itself. Off: it flies on until the battery"
        + " runs flat. Changing it starts the run again"));
    returnHome.setWrapText(true);
    returnHome.setOnAction(e -> {
      if (!quiet) {
        onReturnHome.accept(returnHome.isSelected());
      }
    });
    buildParcel();
    getChildren().addAll(windName, speedRow, fromRow, gustName, gustRow, seedRow, seedNote,
        returnHome, parcelBox);
    show(seed, wind);
  }

  /** A row of toggle buttons, one per choice, of which one is always chosen. */
  /** The parcel's weight: a slider in steps of 0.1 kg, its value, and what it means. */
  private void buildParcel() {
    Label name = new Label("Parcel");
    name.getStyleClass().add("muted");
    parcelSlider.setMajorTickUnit(1);
    parcelSlider.setMinorTickCount((int) Math.round(1 / PARCEL_STEP) - 1);
    parcelSlider.setSnapToTicks(true);
    parcelSlider.setBlockIncrement(PARCEL_STEP);
    parcelSlider.setTooltip(new Tooltip("The weight of the parcel the drone delivers. Changing it"
        + " starts the run again"));
    HBox.setHgrow(parcelSlider, Priority.ALWAYS);
    parcelValue.getStyleClass().addAll("tiny", "mono");
    parcelValue.setMinWidth(Region.USE_PREF_SIZE);
    HBox row = new HBox(8, name, parcelSlider, parcelValue);
    row.setAlignment(Pos.CENTER_LEFT);
    parcelNote.getStyleClass().add("tiny");
    parcelNote.setWrapText(true);
    parcelNote.setMaxWidth(Double.MAX_VALUE);
    parcelNote.setMinHeight(Region.USE_PREF_SIZE);
    parcelBox.getChildren().addAll(row, parcelNote);
    parcelSlider.valueProperty().addListener((seen, was, now) -> {
      showParcelText(rounded(now.doubleValue()));
      if (!parcelSlider.isValueChanging()) {
        applyParcel();
      }
    });
    parcelSlider.valueChangingProperty().addListener((seen, was, changing) -> {
      if (!changing) {
        applyParcel();
      }
    });
    hideParcel();
  }

  private void applyParcel() {
    double kg = rounded(parcelSlider.getValue());
    if (!quiet && kg != parcel) {
      parcel = kg;
      onParcel.accept(kg);
    }
  }

  private void showParcelText(double kg) {
    parcelValue.setText(String.format(Locale.ROOT, "%.1f kg", kg));
    parcelNote.setText(parcelNote(kg, heaviest));
    parcelNote.getStyleClass().remove("warning");
    if (kg > heaviest) {
      parcelNote.getStyleClass().add("warning");
    }
  }

  /** Rounds a weight to the slider's step, so 0.30000000000000004 reads as 0.3. */
  private static double rounded(double kg) {
    return Math.round(kg / PARCEL_STEP) * PARCEL_STEP;
  }

  /**
   * Shows the parcel's weight, for a demonstration whose drone delivers one.
   *
   * @param kg the weight to show, in kg
   * @param most the heaviest parcel the drone can fly with, in kg
   */
  void showParcel(double kg, double most) {
    quiet = true;
    try {
      heaviest = most;
      parcel = rounded(kg);
      parcelSlider.setValue(parcel);
      showParcelText(parcel);
      parcelBox.setVisible(true);
      parcelBox.setManaged(true);
    } finally {
      quiet = false;
    }
  }

  /** Hides the parcel's weight, for a demonstration without a parcel. */
  void hideParcel() {
    parcelBox.setVisible(false);
    parcelBox.setManaged(false);
  }

  /**
   * Sets what happens when the user weighs the parcel differently.
   *
   * @param action told the new weight, in kg
   */
  void setOnParcel(Consumer<Double> action) {
    onParcel = action;
  }

  /**
   * Says what a parcel's weight means for the drone.
   *
   * @param kg the parcel's weight, in kg
   * @param most the heaviest parcel the drone can fly with, in kg
   * @return one or two sentences
   */
  static String parcelNote(double kg, double most) {
    if (kg > most) {
      return String.format(Locale.ROOT, "Too heavy: the drone can fly with at most %.2f kg, so"
          + " it will leave this parcel at the shop and fly home empty.", most);
    }
    return String.format(Locale.ROOT, "The drone can fly with up to %.2f kg. A heavier parcel"
        + " needs more throttle and drains the battery sooner.", most);
  }

  private <T> HBox segmented(ToggleGroup group, List<T> choices, Function<T, String> name,
      Function<T, Object> value, Function<T, String> tip) {
    HBox row = new HBox(2);
    row.getStyleClass().add("segmented-bar");
    for (T choice : choices) {
      ToggleButton button = new ToggleButton(name.apply(choice));
      button.setUserData(value.apply(choice));
      button.setToggleGroup(group);
      button.getStyleClass().add("wind-choice");
      button.setTooltip(new Tooltip(tip.apply(choice)));
      HBox.setHgrow(button, Priority.ALWAYS);
      button.setMaxWidth(Double.MAX_VALUE);
      row.getChildren().add(button);
    }
    group.selectedToggleProperty().addListener((seen, was, now) -> {
      if (now == null) {
        if (was != null) {
          was.setSelected(true); // something is always chosen
        }
        return;
      }
      Wind changed = now.getUserData() instanceof Wind.Gusts gusts
          ? this.wind.withGusts(gusts) : this.wind.withSpeed((Double) now.getUserData());
      if (!changed.equals(this.wind)) {
        this.wind = changed;
        if (!quiet) {
          apply();
        }
      }
    });
    return row;
  }

  /**
   * Shows whether the return-home policy is on, without starting a run.
   *
   * @param on whether it is on
   */
  void showReturnHome(boolean on) {
    quiet = true;
    try {
      returnHome.setSelected(on);
    } finally {
      quiet = false;
    }
  }

  /**
   * Sets what happens when the user switches the return-home policy.
   *
   * @param action gets whether it is now on
   */
  void setOnReturnHome(Consumer<Boolean> action) {
    onReturnHome = action;
  }

  /**
   * Shows another seed and wind, such as a demonstration's own, without starting a run.
   *
   * @param newSeed the seed
   * @param newWind the wind
   */
  void show(long newSeed, Wind newWind) {
    quiet = true;
    try {
      seed = newSeed;
      wind = newWind;
      seedField.setText(Long.toString(newSeed));
      speeds.getToggles().forEach(t ->
          t.setSelected(Math.abs((Double) t.getUserData() - newWind.speed()) < 1e-9));
      gustChoices.getToggles().forEach(t -> t.setSelected(t.getUserData() == newWind.gusts()));
      from.setValue(newWind.from());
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
      seedNote.setText(badSeedNote(seed));
    }
  }

  private void apply() {
    showSummary();
    onApply.accept(seed, wind);
  }

  private void showSummary() {
    summary.setText(String.format(Locale.ROOT, "%.1f m/s", wind.speed()));
    seedField.setDisable(!wind.gusty());
    dice.setDisable(!wind.gusty());
    seedNote.setText(seedNote(wind));
  }

  private static String capitalised(String text) {
    return text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
  }

  /**
   * Says what the seed does in a wind.
   *
   * @param wind the wind
   * @return the note under the seed
   */
  static String seedNote(Wind wind) {
    if (!wind.gusty()) {
      return "The seed sets the pattern of the gusts, and a steady wind has none: pick some gusts"
          + " to use it.";
    }
    return "The seed sets the pattern of the gusts: a new seed gives a different flight, the same"
        + " seed the same flight.";
  }

  /**
   * Says that what was typed is not a seed.
   *
   * @param kept the seed still in use
   * @return the note under the seed
   */
  static String badSeedNote(long kept) {
    return "The seed must be a whole number, such as 42: it is still " + kept + ".";
  }
}
