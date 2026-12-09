package dronesimulation;

import dronesimulation.controller.DemoScenario;
import dronesimulation.controller.HoverFacade;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.view.TextView;
import dronesimulation.view.fx.HoverApp;
import dronesimulation.view.panel.OutcomeLines;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;

/**
 * Entry point for the Hover drone flight simulator.
 *
 * <p>Opens the JavaFX window by default. {@code text} runs the same demo in the console instead.
 * Options: {@code --seed=N} for the wind, {@code --screenshot=file.png} to save pictures of the
 * views and close, {@code --screenshot-at=S} for when to take them, and {@code --report-at=S}
 * for when to stop and show the outcome (60 s unless every drone comes down first), and
 * {@code --wind=S} for the steady wind speed in m/s (0 to 12).
 */
public final class Main {

  private static final double FRAME_SECONDS = 1.0 / 60;

  /** How many seconds of the run the console shows each second, so it ends in good time. */
  private static final double CONSOLE_SPEED = 4;

  /** When the outcome is shown if the drones have not all come down before, in seconds. */
  static final double DEFAULT_REPORT_AT = 60;

  private Main() {
    // entry point only
  }

  /**
   * Starts the simulator.
   *
   * @param args {@code text} for console mode, and the options above
   * @throws InterruptedException if the console loop is interrupted
   */
  public static void main(String[] args) throws InterruptedException {
    boolean text = GraphicsEnvironment.isHeadless();
    long seed = DemoScenario.DEFAULT_SEED;
    Path screenshot = null;
    double screenshotAt = 8;
    double reportAt = DEFAULT_REPORT_AT;
    double wind = DemoScenario.DEFAULT_WIND;
    for (String arg : args) {
      if (arg.equals("text")) {
        text = true;
      } else if (arg.equals("gui")) {
        text = false;
      } else if (arg.startsWith("--seed=")) {
        seed = Long.parseLong(arg.substring("--seed=".length()));
      } else if (arg.startsWith("--screenshot=")) {
        screenshot = Path.of(arg.substring("--screenshot=".length()));
      } else if (arg.startsWith("--screenshot-at=")) {
        screenshotAt = Double.parseDouble(arg.substring("--screenshot-at=".length()));
      } else if (arg.startsWith("--wind=")) {
        wind = Double.parseDouble(arg.substring("--wind=".length()));
      } else if (arg.startsWith("--report-at=")) {
        reportAt = Double.parseDouble(arg.substring("--report-at=".length()));
        if (!(reportAt > 0)) {
          throw new IllegalArgumentException("--report-at must be positive but was " + reportAt);
        }
      } else {
        throw new IllegalArgumentException("Unknown argument: " + arg
            + " (use text, gui, --seed=N, --screenshot=file.png, --screenshot-at=S, --report-at=S, --wind=S)");
      }
    }
    HoverFacade hover = new HoverFacade(new SimulationEngine(DemoScenario.factory(seed, wind)));
    if (!text) {
      HoverApp.open(new HoverApp.Setup(hover, screenshot, screenshotAt, reportAt, seed, wind));
      return;
    }
    TextView view = new TextView();
    WorldSnapshot snapshot = hover.snapshot();
    while (snapshot.time() < reportAt && !hover.report().finished()) {
      snapshot = hover.advance(FRAME_SECONDS * CONSOLE_SPEED);
      view.render(snapshot);
      Thread.sleep((long) (FRAME_SECONDS * 1000));
    }
    view.render(snapshot);
    OutcomeLines.text(hover.report()).forEach(view::showMessage);
  }
}
