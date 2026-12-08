package dronesimulation.view.fx;

import dronesimulation.model.engine.DroneReport;
import dronesimulation.model.engine.FlightReport;
import dronesimulation.view.panel.OutcomeLines;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * The card shown over the views at the end of a run: the headline outcome and a table of how
 * each drone's flight went, with buttons to replay the run or close the card. It only reads the
 * report it is given.
 */
final class OutcomeCard extends VBox {

  private static final String CRASH_COLOUR = "#DC2626";
  private static final String GOOD_COLOUR = "#16A34A";

  private final Label title = new Label();
  private final Label headline = new Label();
  private final GridPane table = new GridPane();

  /**
   * Creates the card, hidden.
   *
   * @param replay what the Replay button does
   */
  OutcomeCard(Runnable replay) {
    super(10);
    setPadding(new Insets(20, 24, 18, 24));
    setMaxWidth(Region.USE_PREF_SIZE);
    setMaxHeight(Region.USE_PREF_SIZE);
    setStyle("-fx-background-color: white; -fx-background-radius: 10;");
    setEffect(new DropShadow(24, Color.rgb(15, 23, 42, 0.35)));
    title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
    headline.setStyle("-fx-font-size: 15px;");
    table.setHgap(18);
    table.setVgap(4);
    table.setPadding(new Insets(6, 0, 6, 0));
    Button again = new Button("Replay");
    again.setDefaultButton(true);
    again.setOnAction(e -> {
      hide();
      replay.run();
    });
    Button close = new Button("Close");
    close.setCancelButton(true);
    close.setOnAction(e -> hide());
    HBox buttons = new HBox(8, again, close);
    buttons.setAlignment(Pos.CENTER_RIGHT);
    getChildren().addAll(title, headline, table, buttons);
    hide();
  }

  /**
   * Fills the card with a report and shows it.
   *
   * @param report the report
   */
  void show(FlightReport report) {
    title.setText(OutcomeLines.title(report));
    headline.setText(report.headline());
    headline.setStyle("-fx-font-size: 15px; -fx-text-fill: "
        + (report.crashes() == 0 ? GOOD_COLOUR : CRASH_COLOUR) + ";");
    table.getChildren().clear();
    for (int c = 0; c < OutcomeLines.COLUMNS.size(); c++) {
      Label heading = new Label(OutcomeLines.COLUMNS.get(c));
      heading.setStyle("-fx-text-fill: #64748B; -fx-font-weight: bold;");
      table.add(heading, c, 0);
    }
    List<DroneReport> drones = report.drones();
    for (int r = 0; r < drones.size(); r++) {
      List<String> row = OutcomeLines.row(drones.get(r));
      for (int c = 0; c < row.size(); c++) {
        Label cell = new Label(row.get(c));
        if (c == 1 && drones.get(r).crashed()) {
          cell.setStyle("-fx-text-fill: " + CRASH_COLOUR + ";");
        } else if (c >= 2) {
          cell.setStyle("-fx-font-family: monospace;");
        }
        table.add(cell, c, r + 1);
      }
    }
    setVisible(true);
    setManaged(true);
  }

  /** Hides the card. */
  void hide() {
    setVisible(false);
    setManaged(false);
  }

  /**
   * Tells whether the card is showing.
   *
   * @return {@code true} if it is
   */
  boolean showing() {
    return isVisible();
  }
}
