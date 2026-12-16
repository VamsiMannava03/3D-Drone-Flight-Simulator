package dronesimulation;

import dronesimulation.controller.DemoScenario;
import dronesimulation.controller.Demonstration;
import dronesimulation.controller.Demonstrations;
import dronesimulation.controller.HoverFacade;
import dronesimulation.controller.ReturnHome;
import dronesimulation.controller.Wind;
import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.SimulationClock;
import dronesimulation.view.TextView;
import dronesimulation.view.fx.HoverApp;
import dronesimulation.view.panel.OutcomeLines;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.util.function.Function;

/**
 * Entry point for the Hover drone flight simulator.
 *
 * <p>Opens the JavaFX window by default. {@code text} runs the same demo in the console instead.
 * Options: {@code --seed=N} for the wind, {@code --screenshot=file.png} to save pictures of the
 * views and close, {@code --screenshot-at=S} for when to take them, and {@code --report-at=S}
 * for when to stop and show the outcome (120 s, unless every drone comes down or the
 * demonstration reaches its outcome first; Free flight and the empty world are not stopped),
 * {@code --wind=S} for the steady wind speed in m/s (0 to 12), {@code --wind-from=W} for where it
 * comes from (such as west or north-east), {@code --gusts=G} for none, light, moderate or strong
 * gusts, {@code --return-home=on} or {@code off} to switch sending drones home on low battery
 * (each demonstration has its own setting otherwise), {@code --parcel=KG} for the weight of the
 * delivery's parcel, and {@code --demo=N} to start on demonstration N (1 for the first) instead
 * of the town.
 */
public final class Main {

  private static final double FRAME_SECONDS = 1.0 / 60;

  /** How many seconds of the run the console shows each second, so it ends in good time. */
  private static final double CONSOLE_SPEED = 4;

  /** When the outcome is shown if the drones have not all come down before, in seconds. */
  static final double DEFAULT_REPORT_AT = 120;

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
    HoverFacade hover = new HoverFacade(new SimulationEngine(options.factory()));
    if (!options.text()) {
      HoverApp.open(new HoverApp.Setup(hover, options.screenshot(), options.screenshotAt(),
          options.reportAt(), options.seed(), options.wind(), options.demo(),
          options.returnHome(), options.parcel()));
      return;
    }
    TextView view = new TextView();
    WorldSnapshot snapshot = hover.snapshot();
    while (snapshot.time() < options.reportAt() && !hover.report().finished()
        && (options.demo() == 0 || !options.demonstration().outcomeReached(snapshot))) {
      snapshot = hover.advance(FRAME_SECONDS * CONSOLE_SPEED);
      view.render(snapshot);
      Thread.sleep((long) (FRAME_SECONDS * 1000));
    }
    view.render(snapshot);
    OutcomeLines.text(hover.report()).forEach(view::showMessage);
  }

  /**
   * The command-line options, checked.
   *
   * @param text whether to run in the console instead of the window
   * @param seed the seed for the wind
   * @param screenshot where to save pictures of the views before closing, or {@code null}
   * @param screenshotAt how many simulated seconds to wait before the pictures
   * @param reportAt when to stop and show the outcome, in simulated seconds
   * @param wind the wind: speed, direction and gusts
   * @param demo the demonstration to start on, from 1, or 0 for the town
   * @param returnHome whether drones are sent home on low battery, or {@code null} to keep the
   *     scenario's own setting
   * @param parcel the weight of the delivery's parcel in kg, or {@code null} for the usual one
   */
  record Options(boolean text, long seed, Path screenshot, double screenshotAt, double reportAt,
      Wind wind, int demo, Boolean returnHome, Double parcel) {

    private static final String USAGE = " (use text, gui, --seed=N, --screenshot=file.png, "
        + "--screenshot-at=S, --report-at=S, --wind=S, --wind-from=W, --gusts=G, "
        + "--return-home=on|off, --parcel=KG, --demo=N)";

    /**
     * Returns the factory of the scenario to run: the town or the demonstration, with the seed,
     * wind, return-home setting and parcel asked for.
     *
     * @return the factory
     */
    Function<SimulationClock, Scenario> factory() {
      Function<SimulationClock, Scenario> base = demo == 0
          ? DemoScenario.factory(seed, wind)
          : demonstration().factory(seed, wind,
              parcel != null ? parcel
                  : demonstration().parcel().map(Demonstration.Parcel::usual).orElse(0.0));
      return returnHome == null ? base : ReturnHome.set(base, returnHome);
    }

    /**
     * Returns the demonstration to start on.
     *
     * @return the demonstration
     * @throws IllegalStateException if the options name none
     */
    Demonstration demonstration() {
      if (demo == 0) {
        throw new IllegalStateException("No demonstration was asked for");
      }
      return Demonstrations.ALL.get(demo - 1);
    }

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
      double reportAt = DEFAULT_REPORT_AT;
      Double speed = null;
      Compass from = null;
      Wind.Gusts gusts = null;
      int demo = 0;
      Boolean returnHome = null;
      Double parcel = null;
      boolean seedGiven = false;
      for (String arg : args) {
        String value = arg.substring(arg.indexOf('=') + 1);
        if (arg.equals("text")) {
          text = true;
        } else if (arg.equals("gui")) {
          text = false;
        } else if (arg.startsWith("--seed=")) {
          try {
            seed = Long.parseLong(value);
            seedGiven = true;
          } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--seed must be a whole number, got \"" + value
                + "\"", e);
          }
        } else if (arg.startsWith("--screenshot=")) {
          if (value.isBlank()) {
            throw new IllegalArgumentException("--screenshot needs a file name");
          }
          try {
            screenshot = Path.of(value);
          } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("--screenshot is not a valid path: " + value, e);
          }
        } else if (arg.startsWith("--screenshot-at=")) {
          screenshotAt = number("--screenshot-at", value, 0, Double.MAX_VALUE, "0 or more");
        } else if (arg.startsWith("--report-at=")) {
          reportAt = number("--report-at", value, Double.MIN_VALUE, Double.MAX_VALUE,
              "more than 0");
        } else if (arg.startsWith("--wind=")) {
          speed = number("--wind", value, 0, Wind.MAX_SPEED, "from 0 to " + (int) Wind.MAX_SPEED);
        } else if (arg.startsWith("--wind-from=")) {
          try {
            from = Wind.direction(value);
          } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("--wind-from: " + e.getMessage(), e);
          }
        } else if (arg.startsWith("--gusts=")) {
          try {
            gusts = Wind.Gusts.named(value);
          } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("--gusts: " + e.getMessage(), e);
          }
        } else if (arg.startsWith("--return-home=")) {
          if (!value.equalsIgnoreCase("on") && !value.equalsIgnoreCase("off")) {
            throw new IllegalArgumentException(
                "--return-home must be on or off, got \"" + value + "\"");
          }
          returnHome = value.equalsIgnoreCase("on");
        } else if (arg.startsWith("--parcel=")) {
          parcel = number("--parcel", value, 0.01, Demonstrations.MAX_PARCEL,
              "from 0.01 to " + (int) Demonstrations.MAX_PARCEL + " kg");
        } else if (arg.startsWith("--demo=")) {
          int count = Demonstrations.ALL.size();
          demo = (int) number("--demo", value, 1, count, "from 1 to " + count);
          if (demo != Double.parseDouble(value)) {
            throw new IllegalArgumentException(
                "--demo must be a whole number from 1 to " + count + ", got \"" + value + "\"");
          }
        } else {
          throw new IllegalArgumentException("Unknown argument: " + arg + USAGE);
        }
      }
      Wind wind = DemoScenario.DEFAULT_WIND;
      if (demo > 0) { // the demonstration's own seed and wind, unless others were given
        Demonstration chosen = Demonstrations.ALL.get(demo - 1);
        seed = seedGiven ? seed : chosen.seed();
        wind = chosen.wind();
      }
      wind = speed == null ? wind : wind.withSpeed(speed);
      wind = from == null ? wind : wind.withFrom(from);
      wind = gusts == null ? wind : wind.withGusts(gusts);
      return new Options(text, seed, screenshot, screenshotAt, reportAt, wind, demo, returnHome,
          parcel);
    }

    /** Reads a finite number from min to max, or throws naming the option. */
    private static double number(String option, String value, double min, double max,
        String range) {
      double number;
      try {
        number = Double.parseDouble(value);
      } catch (NumberFormatException e) {
        number = Double.NaN;
      }
      if (!(number >= min && number <= max)) {
        throw new IllegalArgumentException(
            option + " must be a number " + range + ", got \"" + value + "\"");
      }
      return number;
    }
  }
}
