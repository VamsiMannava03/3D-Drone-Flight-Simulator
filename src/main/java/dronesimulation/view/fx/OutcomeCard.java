package dronesimulation.view.fx;

import dronesimulation.model.engine.DroneReport;
import dronesimulation.model.engine.FlightReport;
import dronesimulation.view.panel.OutcomeLines;
import java.util.List;
import java.util.Locale;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.Duration;

/**
 * The card shown over the views at the end of a run: the headline outcome, stat tiles, and a
 * table of how each drone's flight went, with buttons to replay the run or close the card. It
 * pops in with a short animation and only reads the report it is given.
 */
final class OutcomeCard extends VBox {

  private final Label title = new Label();
  private final Label headline = new Label();
  private final HBox tiles = new HBox(10);
  private final GridPane table = new GridPane();

  /**
   * Creates the card, hidden.
   *
   * @param replay what the Replay button does
   */
  OutcomeCard(Runnable replay) {
    getStyleClass().add("outcome");
    setMaxWidth(Region.USE_PREF_SIZE);
    setMaxHeight(Region.USE_PREF_SIZE);
    setEffect(new DropShadow(40, Color.rgb(0, 0, 0, 0.55)));
    title.getStyleClass().add("outcome-title");
    headline.getStyleClass().add("outcome-headline");
    table.setHgap(22);
    table.setVgap(6);
    Button again = new Button("Replay", Icons.of(Icons.RESET));
    again.getStyleClass().add("primary");
    again.setDefaultButton(true);
    again.setOnAction(e -> {
      hide();
      replay.run();
    });
    Button close = new Button("Close");
    close.getStyleClass().add("ghost");
    close.setCancelButton(true);
    close.setOnAction(e -> hide());
    HBox buttons = new HBox(8, close, again);
    buttons.setAlignment(Pos.CENTER_RIGHT);
    getChildren().addAll(title, headline, tiles, table, buttons);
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
    headline.getStyleClass().removeAll("good", "bad");
    headline.getStyleClass().add(report.crashes() == 0 ? "good" : "bad");
    tiles.getChildren().setAll(
        tile(report.targetsReached() + " / " + report.drones().size(), "targets reached"),
        tile(String.valueOf(report.crashes()), "crashes"),
        tile(String.format(Locale.ROOT, "%.0f m", report.totalDistance()), "flown in all"),
        tile(String.format(Locale.ROOT, "%.1f s", report.time()), "flight time"));
    table.getChildren().clear();
    for (int c = 0; c < OutcomeLines.COLUMNS.size(); c++) {
      Label heading = new Label(OutcomeLines.COLUMNS.get(c).toUpperCase(Locale.ROOT));
      heading.getStyleClass().add("table-head");
      table.add(heading, c, 0);
    }
    List<DroneReport> drones = report.drones();
    for (int r = 0; r < drones.size(); r++) {
      List<String> row = OutcomeLines.row(drones.get(r));
      for (int c = 0; c < row.size(); c++) {
        Label cell = new Label(row.get(c));
        if (c == 1 && drones.get(r).crashed()) {
          cell.getStyleClass().add("crash-text");
        } else if (c >= 2) {
          cell.getStyleClass().add("mono");
        }
        table.add(cell, c, r + 1);
      }
    }
    boolean wasShowing = showing();
    setVisible(true);
    setManaged(true);
    if (!wasShowing) {
      popIn();
    }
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

  private static VBox tile(String value, String label) {
    Label big = new Label(value);
    big.getStyleClass().add("stat-value");
    Label small = new Label(label);
    small.getStyleClass().add("stat-label");
    VBox tile = new VBox(big, small);
    tile.getStyleClass().add("stat-tile");
    return tile;
  }

  private void popIn() {
    FadeTransition fade = new FadeTransition(Duration.millis(220), this);
    fade.setFromValue(0);
    fade.setToValue(1);
    ScaleTransition grow = new ScaleTransition(Duration.millis(220), this);
    grow.setFromX(0.94);
    grow.setFromY(0.94);
    grow.setToX(1);
    grow.setToY(1);
    new ParallelTransition(fade, grow).play();
  }
}
