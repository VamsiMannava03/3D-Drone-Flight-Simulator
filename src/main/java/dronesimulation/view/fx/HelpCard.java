package dronesimulation.view.fx;

import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/** The help card: every keyboard shortcut and mouse action of the window, in two columns. */
final class HelpCard extends VBox {

  /** The keys and what they do. */
  static final List<List<String>> KEYS = List.of(
      List.of("Space", "pause or resume"),
      List.of("S", "one 0.01 s step"),
      List.of("R", "run it again from the start, with your orders: the same run"),
      List.of("+  /  \u2212", "faster or slower"),
      List.of("\u2190  /  \u2192", "back or ahead 1 s (Shift: 10 s)"),
      List.of("Home  /  End", "start or end of the timeline"),
      List.of("1 \u2013 9, Tab", "select a drone"),
      List.of("F", "follow the selected drone"),
      List.of("O", "overview of the town"),
      List.of("V", "switch 3D and 2D views"),
      List.of("P", "retro big pixels on or off in the 3D view"),
      List.of("H", "show or hide this help"),
      List.of("Esc", "close a card, or clear the selection"));

  /** The mouse actions and what they do. */
  static final List<List<String>> MOUSE = List.of(
      List.of("Click a drone", "select it (3D, 2D, its card or an event)"),
      List.of("Double-click a drone", "follow it with the camera"),
      List.of("Double-click the ground", "send the selected drone there (on a mission: a detour, then back to it)"),
      List.of("Drag", "turn the 3D camera"),
      List.of("Right-drag", "move the 3D camera"),
      List.of("Scroll", "zoom"),
      List.of("Click or drag the timeline", "jump to that moment"),
      List.of("Demonstration list", "start another preset, with its steps"),
      List.of("Wind, Seed, dice", "start the demonstration again with them"),
      List.of("Fleet: Add, Remove", "change the drones; the run starts again"),
      List.of("Mission: Add, Fly", "plan steps for the selected drone, then fly"));

  /** Creates the card, hidden. */
  HelpCard() {
    getStyleClass().add("outcome");
    setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    setEffect(new DropShadow(40, Color.rgb(0, 0, 0, 0.55)));
    Label title = new Label("How to fly");
    title.getStyleClass().add("outcome-title");
    Label lead = new Label("Every run with the same seed and wind is the same flight,"
        + " so a crash happens again at the same moment.");
    lead.getStyleClass().add("muted");
    Button close = new Button("Got it");
    close.getStyleClass().add("primary");
    close.setOnAction(e -> hide());
    HBox buttons = new HBox(close);
    buttons.setAlignment(Pos.CENTER_RIGHT);
    HBox columns = new HBox(32, column("KEYBOARD", KEYS), column("MOUSE", MOUSE));
    getChildren().addAll(title, lead, columns, buttons);
    hide();
  }

  /** Shows or hides the card. */
  void toggle() {
    if (isVisible()) {
      hide();
    } else {
      setVisible(true);
      setManaged(true);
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

  private static VBox column(String heading, List<List<String>> rows) {
    GridPane grid = new GridPane();
    grid.setHgap(14);
    grid.setVgap(7);
    for (int r = 0; r < rows.size(); r++) {
      Label key = new Label(rows.get(r).get(0));
      key.getStyleClass().add("key");
      Label what = new Label(rows.get(r).get(1));
      grid.addRow(r, key, what);
    }
    Label head = new Label(heading);
    head.getStyleClass().add("section-title");
    return new VBox(8, head, grid);
  }
}
