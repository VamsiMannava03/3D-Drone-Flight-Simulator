package dronesimulation.view.fx;

import dronesimulation.view.panel.EventAlerts;
import java.util.ArrayDeque;
import java.util.Deque;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * A banner across the top of the view for the moments a watcher must not miss, such as a low
 * battery or a crash: a big headline in the event's colour and one line under it. Alerts that
 * come together are shown one after the other, so "low battery" and then "returning home" both
 * get their turn.
 */
final class Banner extends VBox {

  /** How many alerts may wait their turn; older ones are dropped. */
  static final int MAX_WAITING = 3;

  private static final Duration SHOWN_FOR = Duration.seconds(2.2);

  /** How long an alert stays at least when another is waiting, so a fast run does not lag. */
  private static final Duration SHOWN_AT_LEAST = Duration.seconds(0.9);

  private static final Duration POP = Duration.millis(160);

  private final Label headline = new Label();
  private final Label detail = new Label();
  private final Deque<EventAlerts.Alert> waiting = new ArrayDeque<>();
  private SequentialTransition playing;

  /** Creates the banner, hidden. */
  Banner() {
    super(2);
    getStyleClass().add("banner");
    headline.getStyleClass().add("banner-headline");
    detail.getStyleClass().add("banner-detail");
    detail.setWrapText(true);
    getChildren().addAll(headline, detail);
    setAlignment(Pos.CENTER);
    setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    setMaxWidth(640);
    setMouseTransparent(true);
    setVisible(false);
  }

  /**
   * Shows an alert, after the ones already waiting.
   *
   * @param alert the alert
   */
  void show(EventAlerts.Alert alert) {
    if (waiting.size() >= MAX_WAITING) {
      waiting.removeFirst();
    }
    waiting.addLast(alert);
    if (playing == null) {
      next();
    } else {
      hurry();
    }
  }

  /** Hides the banner and forgets what was waiting, for a new run. */
  void clear() {
    waiting.clear();
    if (playing != null) {
      playing.stop();
      playing = null;
    }
    setVisible(false);
  }

  /**
   * Cuts the alert on show short, so the next one comes: it stays {@link #SHOWN_AT_LEAST} in
   * all, or goes at once if it has been up that long.
   */
  private void hurry() {
    Duration fadeStart = POP.add(SHOWN_FOR);
    Duration elapsed = playing.getCurrentTime();
    Duration leave = fadeStart.subtract(SHOWN_AT_LEAST).add(elapsed);
    if (elapsed.lessThan(fadeStart) && leave.lessThan(fadeStart)) {
      playing.jumpTo(leave);
    } else if (elapsed.lessThan(fadeStart)) {
      playing.jumpTo(fadeStart);
    }
  }

  private void next() {
    EventAlerts.Alert alert = waiting.pollFirst();
    if (alert == null) {
      playing = null;
      setVisible(false);
      return;
    }
    headline.setText(alert.headline());
    detail.setText(alert.detail());
    setStyle("-fx-border-color: " + alert.colour() + ";");
    headline.setStyle("-fx-text-fill: " + alert.colour() + ";");
    setVisible(true);
    setOpacity(0);
    FadeTransition in = new FadeTransition(POP, this);
    in.setToValue(1);
    ScaleTransition pop = new ScaleTransition(POP, this);
    pop.setFromX(1.15);
    pop.setFromY(1.15);
    pop.setToX(1);
    pop.setToY(1);
    FadeTransition out = new FadeTransition(Duration.millis(300), this);
    out.setToValue(0);
    playing = new SequentialTransition(new ParallelTransition(in, pop),
        new PauseTransition(SHOWN_FOR), out);
    playing.setOnFinished(e -> next());
    playing.play();
    if (!waiting.isEmpty()) {
      hurry(); // more are waiting: this one gets its short turn too
    }
  }
}
