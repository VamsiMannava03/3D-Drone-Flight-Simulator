package dronesimulation.view.fx;

import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.StatusLines;
import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * The panel beside the views: the selected drone's live status and the time-stamped event log.
 * Clicking an event selects its drone. It only reads snapshots.
 */
final class SidePanel extends VBox {

  private static final String HEADING = "-fx-font-weight: bold; -fx-font-size: 13px;";

  private final DroneSelection selection;
  private final GridPane status = new GridPane();
  private final ListView<FlightEvent> log = new ListView<>();
  private WorldSnapshot latest;

  /**
   * Creates the panel.
   *
   * @param selection the drone selection it shows and sets
   */
  SidePanel(DroneSelection selection) {
    super(6);
    this.selection = selection;
    setPadding(new Insets(8));
    setPrefWidth(320);
    setMinWidth(260);
    status.setHgap(12);
    status.setVgap(2);
    log.setPlaceholder(new Label("Nothing has happened yet"));
    log.setCellFactory(list -> new EventCell());
    log.getSelectionModel().selectedItemProperty().addListener((seen, was, event) -> {
      if (event != null) {
        selection.set(event.droneId());
      }
    });
    VBox.setVgrow(log, Priority.ALWAYS);
    getChildren().addAll(heading("Selected drone"), status, heading("Event log"), log);
    selection.onChange(id -> showStatus());
  }

  /**
   * Shows a new snapshot: the status of the selected drone and any new events.
   *
   * @param snapshot the snapshot
   */
  void update(WorldSnapshot snapshot) {
    latest = snapshot;
    showStatus();
    List<FlightEvent> events = snapshot.events();
    if (events.size() < log.getItems().size()) {
      log.getItems().clear(); // the simulation was reset
    }
    if (events.size() > log.getItems().size()) {
      log.getItems().addAll(events.subList(log.getItems().size(), events.size()));
      log.scrollTo(log.getItems().size() - 1);
    }
  }

  private void showStatus() {
    DroneSnapshot drone = latest == null ? null : latest.drones().stream()
        .filter(d -> d.id().equals(selection.get())).findFirst().orElse(null);
    List<List<String>> rows = StatusLines.of(drone);
    if (status.getChildren().size() != rows.size() * 2) {
      status.getChildren().clear();
      for (int i = 0; i < rows.size(); i++) {
        Label name = new Label();
        name.setStyle("-fx-text-fill: #64748B;");
        Label value = new Label();
        value.setStyle("-fx-font-family: monospace;");
        status.addRow(i, name, value);
      }
    }
    for (int i = 0; i < rows.size(); i++) {
      ((Label) status.getChildren().get(2 * i)).setText(rows.get(i).get(0));
      ((Label) status.getChildren().get(2 * i + 1)).setText(rows.get(i).get(1));
    }
  }

  private static Label heading(String text) {
    Label label = new Label(text);
    label.setStyle(HEADING);
    label.setPadding(new Insets(6, 0, 0, 0));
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
      setStyle("-fx-font-family: monospace; -fx-text-fill: "
          + StatusLines.colourOf(event.kind()) + ";");
    }
  }
}
