package dronesimulation.view.fx;

import dronesimulation.model.engine.DroneReport;
import dronesimulation.model.engine.FlightReport;
import dronesimulation.view.panel.MissionSummary;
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
 * The card shown over the views at the end of a run: the mission's verdict and its goals ticked
 * or missed, the headline outcome, stat tiles, a table of how each drone's flight went and one of
 * what each achieved (parcel, sent home, battery, crash, no-fly zones), with buttons to replay
 * the run or close the card. It pops in with a short animation and only reads what it is given.
 */
final class OutcomeCard extends VBox {

  private final Label title = new Label();
  private final Label verdict = new Label();
  private final Label reason = new Label();
  private final VBox goals = new VBox(3);
  private final GridPane mission = new GridPane();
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
    mission.setHgap(22);
    mission.setVgap(6);
    verdict.getStyleClass().add("verdict");
    reason.getStyleClass().add("verdict-reason");
    reason.setWrapText(true);
    reason.setMaxWidth(640);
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
    getChildren().addAll(title, verdict, reason, goals, headline, tiles, table, mission,
        buttons);
    hide();
  }

  /**
   * Fills the card with a report and what the mission achieved, and shows it.
   *
   * @param report the report
   * @param summary the mission's verdict, goals and per-drone results
   */
  void show(FlightReport report, MissionSummary summary) {
    title.setText(OutcomeLines.title(report));
    verdict.setText(summary.verdict().headline());
    verdict.getStyleClass().removeAll("good", "bad", "open");
    verdict.getStyleClass().add(switch (summary.verdict()) {
      case SUCCESS -> "good";
      case FAILED -> "bad";
      case OPEN -> "open";
    });
    reason.setText(summary.reason());
    goals.getChildren().clear();
    for (MissionSummary.Goal goal : summary.goals()) {
      Label mark = new Label(goal.met() ? "OK" : "NO");
      mark.getStyleClass().addAll("goal-mark", goal.met() ? "met" : "missed");
      Label text = new Label(goal.text());
      text.getStyleClass().add("goal-text");
      text.setWrapText(true);
      text.setMaxWidth(600);
      HBox line = new HBox(8, mark, text);
      line.setAlignment(Pos.CENTER_LEFT);
      goals.getChildren().add(line);
    }
    goals.setVisible(!summary.goals().isEmpty());
    goals.setManaged(!summary.goals().isEmpty());
    fillMission(summary);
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

  private void fillMission(MissionSummary summary) {
    mission.getChildren().clear();
    for (int c = 0; c < MissionSummary.COLUMNS.size(); c++) {
      Label heading = new Label(MissionSummary.COLUMNS.get(c).toUpperCase(Locale.ROOT));
      heading.getStyleClass().add("table-head");
      mission.add(heading, c, 0);
    }
    List<MissionSummary.DroneOutcome> drones = summary.drones();
    for (int r = 0; r < drones.size(); r++) {
      MissionSummary.DroneOutcome d = drones.get(r);
      List<String> row = d.row();
      for (int c = 0; c < row.size(); c++) {
        Label cell = new Label(row.get(c));
        cell.getStyleClass().add(c == 0 ? "mission-id" : "mono");
        boolean bad = (c == 1 && d.parcel() == MissionSummary.ParcelFate.REFUSED)
            || (c == 3 && d.battery() < 0.2) || (c == 4 && d.crashed())
            || (c == 5 && d.zoneEntries() > 0);
        boolean good = c == 1 && d.parcel() == MissionSummary.ParcelFate.DELIVERED;
        if (bad) {
          cell.getStyleClass().add("crash-text");
        } else if (good) {
          cell.getStyleClass().add("good-text");
        } else if (c == 2 && d.sentHome()) {
          cell.getStyleClass().add("home-text");
        }
        mission.add(cell, c, r + 1);
      }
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
