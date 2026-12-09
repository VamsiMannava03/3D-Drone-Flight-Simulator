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
   * @throws IllegalArgumentException naming the option, for an unknown argument or a bad value
   */
  public static void main(String[] args) throws InterruptedException {
    Options options = Options.parse(args, GraphicsEnvironment.isHeadless());
    HoverFacade hover =
        new HoverFacade(new SimulationEngine(DemoScenario.factory(options.seed())));
    if (!options.text()) {
      HoverApp.open(new HoverApp.Setup(hover, options.screenshot(), options.screenshotAt()));
      return;
    }
    TextView view = new TextView();
    while (true) {
      view.render(hover.advance(FRAME_SECONDS));
      Thread.sleep((long) (FRAME_SECONDS * 1000));
    }
  }

  /**
   * The command-line options, checked.
   *
   * @param text whether to run in the console instead of the window
   * @param seed the seed for the wind
   * @param screenshot where to save pictures of the views before closing, or {@code null}
   * @param screenshotAt how many simulated seconds to wait before the pictures
   */
  record Options(boolean text, long seed, Path screenshot, double screenshotAt) {

    private static final String USAGE =
        " (use text, gui, --seed=N, --screenshot=file.png, --screenshot-at=S)";

    /**
     * Reads the arguments.
     *
     * @param args the command-line arguments
     * @param headless whether there is no screen, which makes console mode the default
     * @return the options
     * @throws IllegalArgumentException naming the option, for an unknown argument or a bad value
     */
    static Options parse(String[] args, boolean headless) {
      boolean text = headless;
      long seed = DemoScenario.DEFAULT_SEED;
      Path screenshot = null;
      double screenshotAt = 8;
      for (String arg : args) {
        if (arg.equals("text")) {
          text = true;
        } else if (arg.equals("gui")) {
          text = false;
        } else if (arg.startsWith("--seed=")) {
          String value = arg.substring("--seed=".length());
          try {
            seed = Long.parseLong(value);
          } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--seed must be a whole number, got \"" + value
                + "\"", e);
          }
        } else if (arg.startsWith("--screenshot=")) {
          String value = arg.substring("--screenshot=".length());
          if (value.isBlank()) {
            throw new IllegalArgumentException("--screenshot needs a file name");
          }
          try {
            screenshot = Path.of(value);
          } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("--screenshot is not a valid path: " + value, e);
          }
        } else if (arg.startsWith("--screenshot-at=")) {
          String value = arg.substring("--screenshot-at=".length());
          try {
            screenshotAt = Double.parseDouble(value);
          } catch (NumberFormatException e) {
            screenshotAt = Double.NaN;
          }
          if (!Double.isFinite(screenshotAt) || screenshotAt < 0) {
            throw new IllegalArgumentException(
                "--screenshot-at must be a number of seconds, 0 or more, got \"" + value + "\"");
          }
        } else {
          throw new IllegalArgumentException("Unknown argument: " + arg + USAGE);
        }
      }
      return new Options(text, seed, screenshot, screenshotAt);
    }
  }
}
