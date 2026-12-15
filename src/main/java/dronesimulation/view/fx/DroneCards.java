package dronesimulation.view.fx;

import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.world.NoFlyZone;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DronePhase;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.StatusLines;
import dronesimulation.view.panel.WindEffect;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

/**
 * One live card per drone: its colour, id, state badge, height, speed and distance to go, its
 * mass and current mission step, its specifications (max thrust, battery capacity and the
 * throttle it needs to hover), and a throttle bar and a battery bar that turns amber, then red, as it runs down. Clicking a card
 * selects the drone; double-clicking also follows it. The selected card is lit up. It only reads
 * snapshots.
 */
final class DroneCards extends VBox {

  private final DroneSelection selection;
  private final DronePalette palette;
  private final Consumer<String> follow;
  private final Map<String, Card> cards = new HashMap<>();
  private List<String> order = List.of();

  /**
   * Creates the cards.
   *
   * @param selection the drone selection the cards show and set
   * @param palette gives each drone its colour
   * @param follow called with a drone's id when its card is double-clicked
   */
  DroneCards(DroneSelection selection, DronePalette palette, Consumer<String> follow) {
    super(8);
    this.selection = selection;
    this.palette = palette;
    this.follow = follow;
    selection.onChange(id -> cards.forEach((key, card) -> card.select(key.equals(id))));
  }

  /**
   * Shows the drones of a snapshot.
   *
   * @param drones the drones, in order
   * @param zones the no-fly zones, to say which a drone is in
   * @param events everything that has happened so far, to tell a drone flying home
   */
  void update(List<DroneSnapshot> drones, List<NoFlyZone> zones, List<FlightEvent> events) {
    List<String> ids = drones.stream().map(DroneSnapshot::id).toList();
    if (!ids.equals(order)) {
      order = ids;
      cards.clear();
      getChildren().clear();
      for (DroneSnapshot d : drones) {
        Card card = new Card(d.id(), palette.colourOf(d.id()));
        card.select(d.id().equals(selection.get()));
        cards.put(d.id(), card);
        getChildren().add(card);
      }
    }
    for (DroneSnapshot d : drones) {
      cards.get(d.id()).show(d, StatusLines.zonesOf(d, zones), DronePhase.of(d, events));
    }
  }

  /** The card of one drone. */
  private final class Card extends VBox {
    private final Label state = new Label();
    private final Label zone = new Label();
    private final Label numbers = new Label();
    private final Label load = new Label();
    private final Label specs = new Label();
    private final Label wind = new Label();
    private final ProgressBar throttle = new ProgressBar(0);
    private final ProgressBar battery = new ProgressBar(1);
    private final Label batteryText = new Label();
    private final Label alert = new Label();
    private DronePhase shownPhase = DronePhase.NORMAL;
    private String batteryShade = "";
    private final Tooltip details = new Tooltip();
    private String shownState = "";

    Card(String id, int rgb) {
      super(6);
      getStyleClass().addAll("card", "drone-card");
      Circle dot = new Circle(5);
      dot.setStyle(String.format("-fx-fill: #%06X;", rgb));
      Label name = new Label(id);
      name.getStyleClass().add("drone-name");
      Region gap = new Region();
      HBox.setHgrow(gap, Priority.ALWAYS);
      state.getStyleClass().add("badge");
      zone.getStyleClass().addAll("badge", "zone-badge");
      zone.setManaged(false);
      zone.setVisible(false);
      HBox head = new HBox(8, dot, name, gap, zone, state);
      head.setAlignment(Pos.CENTER_LEFT);
      numbers.getStyleClass().addAll("mono", "muted", "drone-numbers");
      load.getStyleClass().addAll("mono", "tiny", "drone-numbers");
      specs.getStyleClass().addAll("mono", "tiny", "muted", "drone-numbers");
      wind.getStyleClass().addAll("mono", "tiny", "drone-numbers", "drone-wind");
      throttle.setMaxWidth(Double.MAX_VALUE);
      throttle.getStyleClass().add("throttle");
      throttle.setStyle(String.format("-fx-accent: #%06X;", rgb));
      Label throttleName = new Label("throttle");
      throttleName.getStyleClass().add("tiny");
      HBox.setHgrow(throttle, Priority.ALWAYS);
      HBox bar = new HBox(8, throttleName, throttle);
      bar.setAlignment(Pos.CENTER_LEFT);
      battery.setMaxWidth(Double.MAX_VALUE);
      battery.getStyleClass().addAll("throttle", "battery");
      Label batteryName = new Label("battery");
      batteryName.getStyleClass().add("tiny");
      batteryText.getStyleClass().addAll("tiny", "battery-text");
      HBox.setHgrow(battery, Priority.ALWAYS);
      HBox power = new HBox(8, batteryName, battery, batteryText);
      power.setAlignment(Pos.CENTER_LEFT);
      // the names share one width, so the two bars line up
      throttleName.setMinWidth(54);
      batteryName.setMinWidth(54);
      alert.getStyleClass().add("drone-alert");
      alert.setMaxWidth(Double.MAX_VALUE);
      alert.setManaged(false);
      alert.setVisible(false);
      getChildren().addAll(head, alert, numbers, load, specs, wind, bar, power);
      Tooltip.install(this, details);
      setOnMouseClicked(e -> {
        if (e.getButton() != MouseButton.PRIMARY) {
          return;
        }
        selection.set(id);
        if (e.getClickCount() == 2) {
          follow.accept(id);
        }
      });
    }

    void show(DroneSnapshot d, List<String> zones, DronePhase phase) {
      showPhase(d, phase);
      boolean inZone = !zones.isEmpty();
      if (inZone) {
        zone.setText("NO-FLY " + String.join(", ", zones).toUpperCase(Locale.ROOT));
      }
      zone.setManaged(inZone);
      zone.setVisible(inZone);
      if (!d.state().equals(shownState)) {
        shownState = d.state();
        state.setText(d.state().replace('_', ' '));
        String colour = StatusLines.stateColour(d.state());
        state.setStyle("-fx-text-fill: " + colour + "; -fx-border-color: " + colour + ";");
        pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("crashed"),
            d.crashed());
      }
      numbers.setText(StatusLines.summary(d));
      load.setText(StatusLines.massAndStep(d));
      String spec = StatusLines.specs(d);
      specs.setText(spec);
      specs.setManaged(!spec.isEmpty());
      specs.setVisible(!spec.isEmpty());
      wind.setText(WindEffect.line(d));
      throttle.setProgress(d.crashed() ? 0 : d.throttle());
      battery.setProgress(d.batteryLevel());
      batteryText.setText(StatusLines.batteryPercent(d.batteryLevel()));
      String shade = StatusLines.batteryColour(d.batteryLevel());
      if (!shade.equals(batteryShade)) {
        batteryShade = shade;
        battery.setStyle("-fx-accent: " + shade + ";");
        batteryText.setStyle("-fx-text-fill: " + shade + ";");
      }
      StringBuilder text = new StringBuilder();
      for (List<String> row : StatusLines.of(d)) {
        text.append(row.get(0)).append(": ").append(row.get(1)).append('\n');
      }
      details.setText(text.toString().strip());
    }

    /**
     * Marks the card while the drone is low on battery or flying home: a strip in the phase's
     * colour with the battery left in big type, and a border of that colour.
     */
    private void showPhase(DroneSnapshot d, DronePhase phase) {
      boolean marked = phase == DronePhase.LOW_BATTERY || phase == DronePhase.RETURNING_HOME;
      if (marked) {
        alert.setText(phase.tag(d));
      }
      if (phase == shownPhase) {
        return;
      }
      shownPhase = phase;
      alert.setManaged(marked);
      alert.setVisible(marked);
      alert.setStyle(marked ? "-fx-background-color: " + phase.colour() + ";" : "");
      setStyle(marked ? "-fx-border-color: " + phase.colour() + ";" : "");
      pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("alert"), marked);
      batteryText.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("alert"),
          marked);
    }

    void select(boolean selected) {
      pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("selected"), selected);
    }
  }
}
