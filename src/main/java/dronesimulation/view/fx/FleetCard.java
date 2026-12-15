package dronesimulation.view.fx;

import dronesimulation.controller.FleetEdits;
import dronesimulation.model.drones.DroneType;
import dronesimulation.view.panel.DroneSelection;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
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
import javafx.util.StringConverter;

/**
 * The control panel's add and remove drones: a type, a spot on the ground, an optional
 * payload, and the drone's mass, max thrust and battery (empty for the type's own) for a new
 * drone, and a button that takes the selected drone away. Either change starts
 * the run again from the beginning with the new set of drones. The card only reads what the user
 * typed and passes it on; the window checks it and says what went wrong.
 */
final class FleetCard extends VBox {

  private final ChoiceBox<DroneType> type = new ChoiceBox<>();
  private final TextField spot = new TextField();
  private final TextField payload = new TextField();
  private final TextField mass = new TextField();
  private final TextField thrust = new TextField();
  private final TextField battery = new TextField();
  private final Label message = new Label();

  /**
   * Creates the card.
   *
   * @param selection the selected drone, which Remove takes away
   * @param add asked to add a drone; gives back why it cannot, or an empty string
   * @param remove asked to take a drone away, by id
   */
  FleetCard(DroneSelection selection, Function<FleetEdits.Added, String> add,
      Consumer<String> remove) {
    super(6);
    Objects.requireNonNull(selection, "selection");
    Objects.requireNonNull(add, "add");
    Objects.requireNonNull(remove, "remove");
    getStyleClass().add("card");

    type.getItems().setAll(FleetEdits.TYPES);
    type.setValue(FleetEdits.TYPES.get(0));
    type.setConverter(new StringConverter<>() {
      @Override
      public String toString(DroneType kind) {
        return kind == null ? "" : kind.name().charAt(0) + kind.name().substring(1)
            .toLowerCase(Locale.ROOT);
      }

      @Override
      public DroneType fromString(String text) {
        return DroneType.valueOf(text.toUpperCase(Locale.ROOT));
      }
    });
    spot.setPromptText("x, y (m)");
    spot.setPrefColumnCount(6);
    spot.setTooltip(new Tooltip("Where it stands on the ground, e.g. -10, 5; the pads are"
        + " near 0, 0"));
    payload.setPromptText("kg");
    payload.setPrefColumnCount(3);
    payload.setTooltip(new Tooltip("A payload to carry and drop, in kg; empty for none"));
    mass.setTooltip(new Tooltip("Its own mass without the payload, in kg; empty for the"
        + " type's own"));
    thrust.setTooltip(new Tooltip("The most thrust its motors make, in N; empty for the type's"
        + " own. It must be more than its weight with the payload"));
    battery.setTooltip(new Tooltip("Its battery's capacity, in Wh; empty for the type's own"));
    for (TextField field : new TextField[] {mass, thrust, battery}) {
      field.setPrefColumnCount(4);
      HBox.setHgrow(field, Priority.ALWAYS);
    }
    type.valueProperty().addListener((o, was, now) -> showDefaults(now));
    showDefaults(type.getValue());
    HBox.setHgrow(spot, Priority.ALWAYS);
    Button addButton = new Button("Add");
    addButton.getStyleClass().add("primary");
    addButton.setTooltip(new Tooltip("Add the drone, parked; the run starts again"));
    Runnable adding = () -> say(read(selection, add));
    addButton.setOnAction(e -> adding.run());
    spot.setOnAction(e -> adding.run());
    payload.setOnAction(e -> adding.run());
    mass.setOnAction(e -> adding.run());
    thrust.setOnAction(e -> adding.run());
    battery.setOnAction(e -> adding.run());
    addButton.setMinWidth(Region.USE_PREF_SIZE);
    payload.setMinWidth(Region.USE_PREF_SIZE);
    type.setMinWidth(Region.USE_PREF_SIZE);
    HBox fields = new HBox(6, type, spot, payload);
    fields.setAlignment(Pos.CENTER_LEFT);
    Label specsName = new Label("specs");
    specsName.getStyleClass().add("tiny");
    specsName.setMinWidth(Region.USE_PREF_SIZE);
    HBox specs = new HBox(6, specsName, mass, thrust, battery);
    specs.setAlignment(Pos.CENTER_LEFT);

    Button removeButton = new Button("Remove selected");
    removeButton.getStyleClass().add("ghost");
    removeButton.setTooltip(new Tooltip("Take the selected drone away; the run starts again"));
    removeButton.setOnAction(e -> {
      String id = selection.get();
      if (id == null) {
        say("Select a drone to remove it");
      } else {
        remove.accept(id);
        say(id + " removed");
      }
    });
    removeButton.setMinWidth(Region.USE_PREF_SIZE);
    Region gap = new Region();
    HBox.setHgrow(gap, Priority.ALWAYS);
    HBox buttons = new HBox(6, removeButton, gap, addButton);
    buttons.setAlignment(Pos.CENTER_LEFT);
    Label hint = new Label("A new drone waits on the ground: give it a mission below.");
    hint.getStyleClass().add("tiny");
    hint.setWrapText(true);
    hint.setMaxWidth(Double.MAX_VALUE);
    hint.setMinHeight(Region.USE_PREF_SIZE);
    message.getStyleClass().add("tiny");
    message.setWrapText(true);
    message.setMaxWidth(Double.MAX_VALUE);
    message.setMinHeight(Region.USE_PREF_SIZE);
    getChildren().addAll(fields, specs, buttons, hint, message);
  }

  /** Reads the fields and asks for the drone; returns what to tell the user. */
  private String read(DroneSelection selection, Function<FleetEdits.Added, String> add) {
    String[] numbers = MissionEditorCard.numbersOf(spot.getText()).split(" ");
    if (numbers.length != 2 || numbers[0].isEmpty()) {
      return "Type where it stands as two numbers, x and y, such as -10, 5";
    }
    try {
      double x = Double.parseDouble(numbers[0]);
      double y = Double.parseDouble(numbers[1]);
      DroneType kind = type.getValue();
      double load = numberOr(payload, 0);
      String problem = add.apply(new FleetEdits.Added(kind, "new", x, y, load,
          numberOr(mass, kind.mass()), numberOr(thrust, kind.maxThrust()),
          numberOr(battery, kind.batteryCapacity())));
      if (!problem.isEmpty()) {
        return problem;
      }
      for (TextField field : new TextField[] {spot, payload, mass, thrust, battery}) {
        field.clear();
      }
      return "Added " + selection.get() + ": select it and give it a mission";
    } catch (NumberFormatException e) {
      return "Those are not numbers: " + e.getMessage();
    } catch (IllegalArgumentException e) {
      return e.getMessage();
    }
  }

  /** The number typed in a field, or a default when it is empty. */
  private static double numberOr(TextField field, double otherwise) {
    String text = field.getText().strip();
    return text.isEmpty() ? otherwise : Double.parseDouble(text);
  }

  /** Shows a type's own mass, thrust and battery in the empty fields. */
  private void showDefaults(DroneType kind) {
    mass.setPromptText(String.format(Locale.ROOT, "%.1f kg", kind.mass()));
    thrust.setPromptText(String.format(Locale.ROOT, "%.0f N", kind.maxThrust()));
    battery.setPromptText(String.format(Locale.ROOT, "%.0f Wh", kind.batteryCapacity()));
  }

  private void say(String text) {
    message.setText(text);
  }
}
