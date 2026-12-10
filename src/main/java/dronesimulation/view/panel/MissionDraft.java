package dronesimulation.view.panel;

import dronesimulation.model.missions.MissionFile;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionStep;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The mission being built in the mission editor: its steps in order, which the user adds, moves
 * and removes one at a time. Steps are written as the lines of a mission file
 * ({@link MissionFile}), such as {@code goto 10 0 15}, so the editor and the files agree.
 */
public final class MissionDraft {

  /** The kinds of step, as a mission file names them. */
  public static final List<String> KINDS = List.of("takeoff", "goto", "hover", "drop", "land");

  private final List<MissionStep> steps = new ArrayList<>();
  private final List<Runnable> listeners = new ArrayList<>();

  /** Creates an empty draft. */
  public MissionDraft() {
    // no steps yet
  }

  /**
   * Returns what to type after a kind of step.
   *
   * @param kind one of {@link #KINDS}
   * @return a hint such as {@code "x y z (m)"}, or an empty string if it takes no numbers
   * @throws IllegalArgumentException if the kind is unknown
   */
  public static String hint(String kind) {
    return switch (kind) {
      case "takeoff" -> "altitude (m)";
      case "goto" -> "x y z (m)";
      case "hover" -> "seconds";
      case "drop", "land" -> "";
      default -> throw new IllegalArgumentException("Unknown step kind: " + kind);
    };
  }

  /**
   * Returns a step as a mission file writes it.
   *
   * @param step the step, not {@code null}
   * @return the line, such as {@code "takeoff 15"}
   */
  public static String describe(MissionStep step) {
    return MissionFile.format(new MissionPlan(List.of(step))).strip();
  }

  /**
   * Adds a step at the end.
   *
   * @param kind one of {@link #KINDS}, not {@code null}
   * @param numbers its numbers separated by spaces, such as {@code "10 0 15"}; empty for none
   * @throws NullPointerException if either argument is {@code null}
   * @throws IllegalArgumentException if they do not make a valid step; the message says why
   */
  public void add(String kind, String numbers) {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(numbers, "numbers");
    if (!KINDS.contains(kind)) {
      throw new IllegalArgumentException("Unknown step kind: " + kind);
    }
    String line = (kind + " " + numbers).strip();
    if (line.contains("#") || line.lines().count() > 1) {
      throw new IllegalArgumentException("A step is one line of numbers");
    }
    try {
      steps.add(MissionFile.parse(line).steps().get(0));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException(e.getMessage().replaceFirst("^Line 1: ", ""), e);
    }
    changed();
  }

  /**
   * Removes a step.
   *
   * @param index the step's position, from 0
   * @throws IndexOutOfBoundsException if there is no such step
   */
  public void remove(int index) {
    steps.remove(index);
    changed();
  }

  /**
   * Swaps a step with the one before it; the first step stays where it is.
   *
   * @param index the step's position, from 0
   * @throws IndexOutOfBoundsException if there is no such step
   */
  public void moveUp(int index) {
    Objects.checkIndex(index, steps.size());
    if (index > 0) {
      steps.add(index - 1, steps.remove(index));
      changed();
    }
  }

  /**
   * Swaps a step with the one after it; the last step stays where it is.
   *
   * @param index the step's position, from 0
   * @throws IndexOutOfBoundsException if there is no such step
   */
  public void moveDown(int index) {
    Objects.checkIndex(index, steps.size());
    if (index < steps.size() - 1) {
      steps.add(index + 1, steps.remove(index));
      changed();
    }
  }

  /** Removes every step. */
  public void clear() {
    steps.clear();
    changed();
  }

  /**
   * Replaces the steps with a plan's, for example one loaded from a file.
   *
   * @param plan the plan, not {@code null}
   */
  public void load(MissionPlan plan) {
    Objects.requireNonNull(plan, "plan");
    steps.clear();
    steps.addAll(plan.steps());
    changed();
  }

  /**
   * Returns the steps in order.
   *
   * @return an unmodifiable copy
   */
  public List<MissionStep> steps() {
    return List.copyOf(steps);
  }

  /**
   * Returns whether the draft has no steps.
   *
   * @return {@code true} if it is empty
   */
  public boolean isEmpty() {
    return steps.isEmpty();
  }

  /**
   * Returns the draft as a plan to check, save or fly.
   *
   * @return the plan
   * @throws IllegalStateException if the draft has no steps
   */
  public MissionPlan toPlan() {
    if (steps.isEmpty()) {
      throw new IllegalStateException("The mission has no steps yet");
    }
    return new MissionPlan(steps);
  }

  /**
   * Adds a listener called after every change.
   *
   * @param listener the listener, not {@code null}
   */
  public void onChange(Runnable listener) {
    listeners.add(Objects.requireNonNull(listener, "listener"));
  }

  private void changed() {
    listeners.forEach(Runnable::run);
  }
}
