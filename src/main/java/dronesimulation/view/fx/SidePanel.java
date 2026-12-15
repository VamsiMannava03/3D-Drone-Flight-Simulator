package dronesimulation.view.fx;

import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.RefreshGate;
import dronesimulation.view.panel.StatusLines;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * The panel beside the views: the scenario controls, a live card for each drone with the controls
 * to add and remove drones, the mission
 * editor, a telemetry chart and the time-stamped event log.
 * Clicking a card or an event selects its drone. It only reads snapshots.
 */
final class SidePanel extends VBox {

  /** The least height of the event log, so a small screen scrolls the panel instead. */
  private static final double LOG_MIN_HEIGHT = 170;

  private final DroneCards cards;
  private final TelemetryChart chart;
  private final MissionEditorCard missions;
  private final DemonstrationCard demo;
  private final ListView<FlightEvent> log = new ListView<>();
  private final RefreshGate gate = new RefreshGate();

  /**
   * Creates the panel.
   *
   * @param selection the drone selection it shows and sets
   * @param palette gives each drone its colour
   * @param follow called with a drone's id when its card is double-clicked
   * @param demo the demonstration picker, shown at the top
   * @param scenario the wind and seed controls, shown under it to adjust the run
   * @param fleet the controls that add and remove drones, under the drones' cards
   * @param missionActions how the mission editor checks and flies a mission
   */
  SidePanel(DroneSelection selection, DronePalette palette, Consumer<String> follow,
      DemonstrationCard demo, ScenarioCard scenario, FleetCard fleet,
      MissionEditorCard.Actions missionActions) {
    this.demo = demo;
    getStyleClass().add("side-panel");
    setPrefWidth(340);
    setMinWidth(280);
    cards = new DroneCards(selection, palette, follow);
    log.setPlaceholder(new Label("Nothing has happened yet"));
    log.setCellFactory(list -> new EventCell());
    log.getSelectionModel().selectedItemProperty().addListener((seen, was, event) -> {
      if (event != null) {
        selection.set(event.droneId());
      }
    });
    VBox.setVgrow(log, Priority.ALWAYS);
    log.setMinHeight(LOG_MIN_HEIGHT);
    chart = new TelemetryChart(selection, palette);
    missions = new MissionEditorCard(selection, missionActions);
    getChildren().addAll(heading("DEMONSTRATION"), demo, heading("ADJUST"), scenario,
        heading("DRONES"), cards, fleet,
        heading("MISSION"), missions,
        heading("TELEMETRY \u00B7 LAST 30 S"), chart, heading("EVENT LOG"), log);
  }

  /**
   * Shows a new snapshot: the drones' cards and any new events. The chart records every
   * snapshot, but the panel is only redrawn when the {@link RefreshGate} says so, which keeps
   * the window smooth.
   *
   * @param snapshot the snapshot
   */
  void update(WorldSnapshot snapshot) {
    chart.record(snapshot);
    if (!gate.due(snapshot, System.nanoTime())) {
      return;
    }
    demo.update(snapshot);
    cards.update(snapshot.drones(), snapshot.zones(), snapshot.events());
    chart.draw();
    missions.refresh(snapshot); // the drone moved on, so a step may have become possible or not
    List<FlightEvent> events = snapshot.events();
    List<FlightEvent> shown = log.getItems();
    boolean rewritten = events.size() < shown.size()
        || (!shown.isEmpty() && !events.get(shown.size() - 1).equals(shown.get(shown.size() - 1)));
    if (rewritten) {
      shown.clear(); // the run was reset or jumped back
    }
    if (events.size() > shown.size()) {
      shown.addAll(events.subList(shown.size(), events.size()));
      log.scrollTo(shown.size() - 1);
    }
  }

  private static Label heading(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("section-title");
    return label;
  }

  /** One line of the log, in its kind's colour. */
  private static final class EventCell extends ListCell<FlightEvent> {
    @Override
    protected void updateItem(FlightEvent event, boolean empty) {
      super.updateItem(event, empty);
      if (empty || event == null) {
        setText(null);
        setStyle("");
        return;
      }
      setText(event.message());
      setStyle("-fx-font-family: 'VT323', monospace; -fx-font-size: 17px; -fx-text-fill: "
          + StatusLines.colourOf(event.kind()) + ";");
    }
  }
}
