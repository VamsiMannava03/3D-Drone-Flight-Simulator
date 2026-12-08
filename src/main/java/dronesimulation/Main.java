package dronesimulation;

import dronesimulation.controller.DemoScenario;
import dronesimulation.controller.HoverFacade;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.view.TextView;
import dronesimulation.view.fx.HoverApp;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;

/**
 * Entry point for the Hover drone flight simulator.
 *
 * <p>Opens the JavaFX window by default. {@code text} runs the same demo in the console instead.
 * Options: {@code --seed=N} for the wind, {@code --screenshot=file.png} to save pictures of the
 * views and close, and {@code --screenshot-at=S} for when to take them.
 */
public final class Main {

  private static final double FRAME_SECONDS = 1.0 / 60;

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
      } else {
        throw new IllegalArgumentException("Unknown argument: " + arg
            + " (use text, gui, --seed=N, --screenshot=file.png, --screenshot-at=S)");
      }
    }
    HoverFacade hover = new HoverFacade(new SimulationEngine(DemoScenario.factory(seed)));
    if (!text) {
      HoverApp.open(new HoverApp.Setup(hover, screenshot, screenshotAt));
      return;
    }
    TextView view = new TextView();
    while (true) {
      view.render(hover.advance(FRAME_SECONDS));
      Thread.sleep((long) (FRAME_SECONDS * 1000));
    }
  }
}
