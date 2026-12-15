package dronesimulation.model.missions;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Payload;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Reads and writes missions as plain text, one step per line.
 *
 * <pre>
 * # blank lines and text after # are ignored
 * pickup 0.5     # load a payload of this mass in kg, on the ground
 * takeoff 15     # altitude in m
 * goto 10 0 15   # x y z in m
 * drop
 * hover 10       # seconds
 * land
 * </pre>
 *
 * <p>Step names ignore case, and numbers are plain decimals such as {@code -2.5} or {@code 1e-3}.
 */
public final class MissionFile {

  private static final String BYTE_ORDER_MARK = "\uFEFF";
  private static final Pattern NUMBER =
      Pattern.compile("[-+]?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?");

  private MissionFile() {
    // static methods only
  }

  /**
   * Loads a mission from a file.
   *
   * @param path the file, not {@code null}
   * @return the mission
   * @throws IOException if the file cannot be read
   * @throws IllegalArgumentException if the file is not a valid mission
   */
  public static MissionPlan load(Path path) throws IOException {
    return parse(Files.readString(Objects.requireNonNull(path, "path must not be null"),
        StandardCharsets.UTF_8));
  }

  /**
   * Saves a mission to a file, replacing it if it exists.
   *
   * @param plan the mission, not {@code null}
   * @param path the file, not {@code null}
   * @throws IOException if the file cannot be written
   * @throws IllegalArgumentException if the plan has a step this format cannot store
   */
  public static void save(MissionPlan plan, Path path) throws IOException {
    Files.writeString(Objects.requireNonNull(path, "path must not be null"), format(plan),
        StandardCharsets.UTF_8);
  }

  /**
   * Reads a mission from text.
   *
   * @param text the mission text, not {@code null}
   * @return the mission
   * @throws IllegalArgumentException if a line is not a valid step, naming the line, or there are
   *     no steps
   */
  public static MissionPlan parse(String text) {
    Objects.requireNonNull(text, "text must not be null");
    List<MissionStep> steps = new ArrayList<>();
    String[] lines = text.replace(BYTE_ORDER_MARK, "").split("\\R", -1);
    for (int i = 0; i < lines.length; i++) {
      int comment = lines[i].indexOf('#');
      String line = (comment < 0 ? lines[i] : lines[i].substring(0, comment))
          .replaceAll("^\\h+|\\h+$", "");
      if (line.isEmpty()) {
        continue;
      }
      try {
        steps.add(parseStep(line.split("\\h+")));
      } catch (IllegalArgumentException e) {
        throw new IllegalArgumentException("Line " + (i + 1) + ": " + e.getMessage(), e);
      }
    }
    if (steps.isEmpty()) {
      throw new IllegalArgumentException("A mission needs at least one step");
    }
    return new MissionPlan(steps);
  }

  /**
   * Writes a mission as text that {@link #parse(String)} reads back to the same steps.
   *
   * @param plan the mission, not {@code null}
   * @return the mission text
   * @throws IllegalArgumentException if the plan has a step this format cannot store
   */
  public static String format(MissionPlan plan) {
    Objects.requireNonNull(plan, "plan must not be null");
    StringBuilder text = new StringBuilder();
    for (MissionStep step : plan.steps()) {
      text.append(formatStep(step)).append('\n');
    }
    return text.toString();
  }

  private static MissionStep parseStep(String[] words) {
    String command = words[0].toLowerCase(Locale.ROOT);
    return switch (command) {
      case "takeoff" -> new TakeOffStep(numbers(words, 1)[0]);
      case "goto" -> {
        double[] p = numbers(words, 3);
        yield new GoToStep(new Vector3D(p[0], p[1], p[2]));
      }
      case "hover" -> new HoverStep(numbers(words, 1)[0]);
      case "pickup" -> new PickUpPayloadStep(new Payload(numbers(words, 1)[0]));
      case "drop" -> {
        numbers(words, 0);
        yield new DropPayloadStep();
      }
      case "land" -> {
        numbers(words, 0);
        yield new LandStep();
      }
      default -> throw new IllegalArgumentException("unknown step '" + command + "'");
    };
  }

  private static double[] numbers(String[] words, int count) {
    if (words.length - 1 != count) {
      throw new IllegalArgumentException(
          "'" + words[0] + "' needs " + count + " number(s) but has " + (words.length - 1));
    }
    double[] values = new double[count];
    for (int i = 0; i < count; i++) {
      String word = words[i + 1];
      if (!NUMBER.matcher(word).matches()) {
        throw new IllegalArgumentException("'" + word + "' is not a number");
      }
      values[i] = Double.parseDouble(word);
    }
    return values;
  }

  private static String formatStep(MissionStep step) {
    if (step instanceof TakeOffStep s) {
      return "takeoff " + s.getAltitude();
    }
    if (step instanceof GoToStep s) {
      Vector3D p = s.getTarget();
      return "goto " + p.x() + " " + p.y() + " " + p.z();
    }
    if (step instanceof HoverStep s) {
      return "hover " + s.getDuration();
    }
    if (step instanceof PickUpPayloadStep s) {
      return "pickup " + s.getPayload().mass();
    }
    if (step instanceof DropPayloadStep) {
      return "drop";
    }
    if (step instanceof LandStep) {
      return "land";
    }
    throw new IllegalArgumentException(
        "Cannot save a " + step.getClass().getSimpleName() + " to a mission file");
  }
}
