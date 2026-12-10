package dronesimulation.view.fx;

import dronesimulation.view.panel.DroneSelection;
import java.util.Objects;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * The mission editor in the side panel, where a mission for the selected drone is built step
 * by step, checked, saved and loaded.
 *
 * <p>For now it only says which drone a mission would be planned for. The editing itself is to
 * be built here: keep the steps and their checks in a plain class in
 * {@code dronesimulation.view.panel} (using the team's {@code MissionStep},
 * {@code MissionValidator} and {@code MissionFile}), so it can be unit tested, and keep this
 * card to showing it. The side panel already shows this card, under the drones.
 */
final class MissionEditorCard extends VBox {

  private final Label target = new Label();

  /**
   * Creates the card.
   *
   * @param selection the selected drone, whose mission is edited
   */
  MissionEditorCard(DroneSelection selection) {
    Objects.requireNonNull(selection, "selection");
    getStyleClass().add("card");
    target.getStyleClass().add("muted");
    target.setWrapText(true);
    Label soon = new Label("The mission editor is coming soon.");
    soon.getStyleClass().add("tiny");
    getChildren().addAll(target, soon);
    show(selection.get());
    selection.onChange(this::show);
  }

  /** Says which drone a mission would be planned for. */
  private void show(String droneId) {
    target.setText(droneId == null ? "Pick a drone to plan its mission"
        : "Mission for " + droneId);
  }
}
