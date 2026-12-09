package dronesimulation.view.fx;

import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.panel.DronePalette;
import dronesimulation.view.panel.DroneSelection;
import dronesimulation.view.panel.StatusLines;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * The panel beside the views: a live card for each drone and the time-stamped event log.
 * Clicking a card or an event selects its drone. It only reads snapshots.
 */
final class SidePanel extends VBox {

  private final DroneCards cards;
  private final ListView<FlightEvent> log = new ListView<>();

  /**
   * Creates the panel.
   *
   * @param selection the drone selection it shows and sets
   * @param palette gives each drone its colour
   * @param follow called with a drone's id when its card is double-clicked
   */
  SidePanel(DroneSelection selection, DronePalette palette, Consumer<String> follow) {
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
    getChildren().addAll(heading("DRONES"), cards, heading("EVENT LOG"), log);
  }

  /**
   * Shows a new snapshot: the drones' cards and any new events.
   *
   * @param snapshot the snapshot
   */
  void update(WorldSnapshot snapshot) {
    cards.update(snapshot.drones());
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

  /**
   * Adds a section to the panel under the cards, such as the telemetry chart.
   *
   * @param title the section's heading
   * @param content what it shows
   */
  void addSection(String title, javafx.scene.Node content) {
    int at = getChildren().indexOf(cards) + 1;
    getChildren().add(at, content);
    getChildren().add(at, heading(title));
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
      setStyle("-fx-font-family: 'Cascadia Mono', 'Consolas', monospace; -fx-text-fill: "
          + StatusLines.colourOf(event.kind()) + ";");
    }
  }
}
