package dronesimulation.controller;

import dronesimulation.model.engine.Scenario;
import dronesimulation.model.engine.WorldSnapshot;
import dronesimulation.model.physics.SimulationClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A ready-made scenario that shows one thing the simulator does, told as a short lesson: what
 * it is for, the steps it goes through, and the outcome to expect. The window ticks each step
 * off as it happens, and the wind and seed can be changed afterwards to try variations.
 *
 * @param title the short name, such as {@code "Collisions"}
 * @param purpose what it shows, in one or two sentences
 * @param steps what happens, in order; each can be checked on a snapshot
 * @param outcome what the run should end with
 * @param wind the wind it starts with: speed, direction and gusts
 * @param seed the seed of the gusts it starts with
 * @param builder builds its scenario for a seed, a wind and the engine's clock
 */
public record Demonstration(String title, String purpose, List<Step> steps, String outcome,
    Wind wind, long seed, Builder builder) {

  /**
   * Builds a demonstration's scenario. It is called again for every new run, so it must build
   * new drones, controllers and missions every time.
   */
  @FunctionalInterface
  public interface Builder {

    /**
     * Builds the scenario.
     *
     * @param seed the seed of the gusts
     * @param wind the wind
     * @param clock the engine's clock, for the gusts
     * @return the scenario
     */
    Scenario build(long seed, Wind wind, SimulationClock clock);

    /**
     * Builds the scenario with a parcel of another weight. A demonstration without a parcel
     * ignores it.
     *
     * @param seed the seed of the gusts
     * @param wind the wind
     * @param parcel the parcel's mass, in kg
     * @param clock the engine's clock, for the gusts
     * @return the scenario
     */
    default Scenario build(long seed, Wind wind, double parcel, SimulationClock clock) {
      return build(seed, wind, clock);
    }

    /**
     * Returns the parcel this demonstration's drone delivers, if it has one.
     *
     * @return the parcel's usual weight and the heaviest the drone can take, or empty if there
     *     is no parcel to weigh
     */
    default Optional<Parcel> parcel() {
      return Optional.empty();
    }
  }

  /**
   * The parcel a demonstration's drone delivers, which the user may weigh differently.
   *
   * @param usual its usual mass, in kg
   * @param heaviest the heaviest parcel the drone can fly with, in kg; a heavier one is refused
   */
  public record Parcel(double usual, double heaviest) {

    /**
     * Checks the weights.
     *
     * @throws IllegalArgumentException if a weight is not positive and finite
     */
    public Parcel {
      if (!(usual > 0) || !(heaviest > 0) || Double.isInfinite(usual)
          || Double.isInfinite(heaviest)) {
        throw new IllegalArgumentException(
            "Parcel weights must be positive and finite but were " + usual + " and " + heaviest);
      }
    }
  }

  /**
   * One step of a demonstration.
   *
   * @param text what happens, or what to try, such as {@code "q1 hits Tower A and crashes"}
   * @param check tells from a snapshot whether it has happened yet, or {@code null} for a step
   *     that is a suggestion to the user rather than something the run does
   */
  public record Step(String text, Predicate<WorldSnapshot> check) {

    /**
     * Checks the step.
     *
     * @throws NullPointerException if the text is {@code null}
     * @throws IllegalArgumentException if the text is blank
     */
    public Step {
      Objects.requireNonNull(text, "text must not be null");
      if (text.isBlank()) {
        throw new IllegalArgumentException("A step needs some text");
      }
    }

    /**
     * Makes a step the user is asked to try, which the run cannot check.
     *
     * @param text what to try
     * @return the step
     */
    public static Step tryThis(String text) {
      return new Step(text, null);
    }

    /**
     * Tells whether this step can be checked on a snapshot.
     *
     * @return {@code true} if it has a check
     */
    public boolean checkable() {
      return check != null;
    }
  }

  /**
   * Checks the demonstration.
   *
   * @throws NullPointerException if a text, the steps, the wind or the builder is {@code null}
   * @throws IllegalArgumentException if a text is blank or there are no steps
   */
  public Demonstration {
    Objects.requireNonNull(title, "title must not be null");
    Objects.requireNonNull(purpose, "purpose must not be null");
    Objects.requireNonNull(outcome, "outcome must not be null");
    Objects.requireNonNull(wind, "wind must not be null");
    Objects.requireNonNull(builder, "builder must not be null");
    steps = List.copyOf(steps);
    if (title.isBlank() || purpose.isBlank() || outcome.isBlank()) {
      throw new IllegalArgumentException("A demonstration needs a title, a purpose and an outcome");
    }
    if (steps.isEmpty()) {
      throw new IllegalArgumentException("A demonstration needs at least one step");
    }
  }

  /**
   * Returns the factory a run of this demonstration is built with.
   *
   * @param runSeed the seed of the gusts
   * @param runWind the wind, not {@code null}
   * @return a factory that builds a fresh scenario every time it is called
   * @throws NullPointerException if the wind is {@code null}
   */
  public Function<SimulationClock, Scenario> factory(long runSeed, Wind runWind) {
    Objects.requireNonNull(runWind, "wind must not be null");
    return clock -> builder.build(runSeed, runWind, clock);
  }

  /**
   * Returns the factory for a run with this demonstration's own wind at another speed, keeping
   * its direction and gusts.
   *
   * @param runSeed the seed of the gusts
   * @param runSpeed the steady wind speed, in m/s, from 0 to {@link Wind#MAX_SPEED}
   * @return a factory that builds a fresh scenario every time it is called
   * @throws IllegalArgumentException if the speed is out of range
   */
  public Function<SimulationClock, Scenario> factory(long runSeed, double runSpeed) {
    return factory(runSeed, wind.withSpeed(runSpeed));
  }

  /**
   * Returns the factory for a run with a parcel of another weight. A demonstration without a
   * parcel ignores the weight.
   *
   * @param runSeed the seed of the gusts
   * @param runWind the wind, not {@code null}
   * @param parcel the parcel's mass, in kg
   * @return a factory that builds a fresh scenario every time it is called
   * @throws NullPointerException if the wind is {@code null}
   */
  public Function<SimulationClock, Scenario> factory(long runSeed, Wind runWind, double parcel) {
    Objects.requireNonNull(runWind, "wind must not be null");
    return clock -> builder.build(runSeed, runWind, parcel, clock);
  }

  /**
   * Returns the parcel this demonstration's drone delivers, if it has one: the window then lets
   * the user weigh it.
   *
   * @return its usual weight and the heaviest the drone can take, or empty
   */
  public Optional<Parcel> parcel() {
    return builder.parcel();
  }

  /**
   * Tells which steps have happened in a snapshot of a run. The steps are a sequence: a step
   * counts as done only once every step before it is done, so they tick off in order on screen.
   *
   * @param snapshot the snapshot
   * @return for each step, {@code true} if it has happened, {@code false} if not yet, and
   *     {@code null} for a step the run cannot check
   */
  public List<Boolean> progress(WorldSnapshot snapshot) {
    Objects.requireNonNull(snapshot, "snapshot must not be null");
    List<Boolean> done = new ArrayList<>();
    boolean before = true;
    for (Step step : steps) {
      if (step.checkable()) {
        before = before && step.check().test(snapshot);
        done.add(before);
      } else {
        done.add(null);
      }
    }
    return done;
  }

  /**
   * Tells whether every step the run can check has happened, so the outcome is reached.
   *
   * @param snapshot the snapshot
   * @return {@code true} when all checkable steps are done
   */
  public boolean finished(WorldSnapshot snapshot) {
    return progress(snapshot).stream().noneMatch(Boolean.FALSE::equals);
  }

  /**
   * Tells whether the run has reached the outcome the demonstration promises, so the flight
   * report can be shown: every step it can check has happened. A demonstration with no step to
   * check, such as free flight, never reaches it by itself.
   *
   * @param snapshot the snapshot
   * @return {@code true} once a demonstration with checkable steps has finished
   */
  public boolean outcomeReached(WorldSnapshot snapshot) {
    return outcomeReached(progress(snapshot));
  }

  /**
   * Tells whether a demonstration's progress means its outcome is reached: it has at least one
   * step to check, and every step it can check is done.
   *
   * @param progress the progress, as {@link #progress(WorldSnapshot)} gives it
   * @return {@code true} if the outcome is reached
   * @throws NullPointerException if the progress is {@code null}
   */
  public static boolean outcomeReached(List<Boolean> progress) {
    return progress.contains(Boolean.TRUE) && !progress.contains(Boolean.FALSE);
  }
}
