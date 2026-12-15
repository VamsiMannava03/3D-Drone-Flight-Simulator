package dronesimulation.view.fx;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Short messages that slide in over the top right of the views and fade away, newest at the
 * bottom, at most {@link #MAX_SHOWN} at a time.
 */
final class Toasts extends VBox {

  /** The most messages shown at once; older ones go first. */
  static final int MAX_SHOWN = 4;

  private static final Duration SHOWN_FOR = Duration.seconds(3.2);
  private static final Duration STRONG_FOR = Duration.seconds(6);

  /** Creates an empty stack of messages. */
  Toasts() {
    super(8);
    setAlignment(Pos.TOP_RIGHT);
    setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    setPickOnBounds(false);
    setMouseTransparent(true);
  }

  /**
   * Shows a message.
   *
   * @param text the message
   * @param colour the CSS colour of its accent stripe, such as {@code "#F87171"}
   */
  void show(String text, String colour) {
    show(text, colour, false);
  }

  /**
   * Shows a note, strong for an event that matters: bigger, tinted with its colour, and shown
   * for longer.
   *
   * @param text what to say
   * @param colour the CSS colour of its edge
   * @param strong whether the note is for an event that matters
   */
  void show(String text, String colour, boolean strong) {
    Label toast = new Label(text);
    toast.getStyleClass().add("toast");
    if (strong) {
      toast.getStyleClass().add("toast-strong");
    }
    toast.setStyle("-fx-border-color: transparent transparent transparent " + colour + ";");
    if (getChildren().size() >= MAX_SHOWN) {
      getChildren().remove(0);
    }
    getChildren().add(toast);
    toast.setOpacity(0);
    toast.setTranslateX(30);
    FadeTransition in = new FadeTransition(Duration.millis(180), toast);
    in.setToValue(1);
    TranslateTransition slide = new TranslateTransition(Duration.millis(180), toast);
    slide.setToX(0);
    FadeTransition out = new FadeTransition(Duration.millis(450), toast);
    out.setToValue(0);
    SequentialTransition life = new SequentialTransition(
        new javafx.animation.ParallelTransition(in, slide),
        new PauseTransition(strong ? STRONG_FOR : SHOWN_FOR), out);
    life.setOnFinished(e -> getChildren().remove(toast));
    life.play();
  }
}
