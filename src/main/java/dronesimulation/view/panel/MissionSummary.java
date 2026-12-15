package dronesimulation.view.panel;

import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * What a run achieved, for the outcome card: a verdict on the demonstration's mission, its goals
 * ticked or missed, and for each drone what became of its parcel, whether it was sent home, the
 * battery it ended with, whether it crashed and how often it entered a no-fly zone. It is read
 * from a snapshot and its event log only.
 *
 * @param verdict whether the mission succeeded
 * @param reason one line on why
 * @param goals the goals the run can be checked against, in order
 * @param drones one line per drone, in the snapshot's order
 */
public record MissionSummary(Verdict verdict, String reason, List<Goal> goals,
    List<DroneOutcome> drones) {

  /** The columns of the per-drone table. */
  public static final List<String> COLUMNS =
      List.of("Drone", "Parcel", "Sent home", "Battery", "Crashed", "No-fly");

  /** How the mission went. */
  public enum Verdict {
    /** Every goal was met. */
    SUCCESS("MISSION SUCCESS"),
    /** A goal was missed. */
    FAILED("MISSION FAILED"),
    /** The run has no goal to check, such as a free flight. */
    OPEN("RUN OVER");

    private final String headline;

    Verdict(String headline) {
      this.headline = headline;
    }

    /**
     * Returns the verdict as the card shows it.
     *
     * @return such as {@code "MISSION SUCCESS"}
     */
    public String headline() {
      return headline;
    }
  }

  /**
   * One goal of the demonstration.
   *
   * @param text what should happen
   * @param met whether it did
   */
  public record Goal(String text, boolean met) {

    /**
     * Checks the goal.
     *
     * @throws NullPointerException if the text is {@code null}
     */
    public Goal {
      Objects.requireNonNull(text, "text must not be null");
    }
  }

  /** What became of a drone's parcel. */
  public enum ParcelFate {
    /** It had no parcel. */
    NONE("—"),
    /** It took a parcel and still carries it. */
    CARRIED("still aboard"),
    /** It let the parcel go. */
    DELIVERED("delivered"),
    /** The parcel was too heavy and was left behind. */
    REFUSED("refused");

    private final String text;

    ParcelFate(String text) {
      this.text = text;
    }

    /**
     * Returns the fate as the card shows it.
     *
     * @return such as {@code "delivered"}
     */
    public String text() {
      return text;
    }
  }

  /**
   * How one drone's run ended.
   *
   * @param id the drone's id
   * @param parcel what became of its parcel
   * @param sentHome whether the return-home policy sent it home
   * @param battery the battery left, from 0 to 1
   * @param crashed whether it crashed
   * @param zoneEntries how many times it entered a no-fly zone
   */
  public record DroneOutcome(String id, ParcelFate parcel, boolean sentHome, double battery,
      boolean crashed, int zoneEntries) {

    /**
     * Checks the outcome.
     *
     * @throws NullPointerException if the id or the parcel is {@code null}
     */
    public DroneOutcome {
      Objects.requireNonNull(id, "id must not be null");
      Objects.requireNonNull(parcel, "parcel must not be null");
    }

    /**
     * Returns the outcome as a row of the per-drone table, in {@link #COLUMNS} order.
     *
     * @return the cells
     */
    public List<String> row() {
      return List.of(id, parcel.text(), sentHome ? "yes" : "no",
          String.format(Locale.ROOT, "%.0f %%", Math.max(0, battery) * 100),
          crashed ? "yes" : "no", zoneEntries == 0 ? "never" : zoneEntries + "×");
    }
  }

  /**
   * Checks the summary and copies its lists.
   *
   * @throws NullPointerException if any part is {@code null}
   */
  public MissionSummary {
    Objects.requireNonNull(verdict, "verdict must not be null");
    Objects.requireNonNull(reason, "reason must not be null");
    goals = List.copyOf(goals);
    drones = List.copyOf(drones);
  }

  /**
   * Sums a run up.
   *
   * @param snapshot the run as it ended, with its event log
   * @param steps the demonstration's steps, in order
   * @param progress which steps are done, as the demonstration tells it: {@code null} for a step
   *     that cannot be checked
   * @return the summary
   * @throws IllegalArgumentException if the steps and the progress differ in length
   */
  public static MissionSummary of(WorldSnapshot snapshot, List<String> steps,
      List<Boolean> progress) {
    Objects.requireNonNull(snapshot, "snapshot must not be null");
    if (steps.size() != progress.size()) {
      throw new IllegalArgumentException("each step needs its progress");
    }
    List<Goal> goals = new ArrayList<>();
    for (int i = 0; i < steps.size(); i++) {
      if (progress.get(i) != null) {
        goals.add(new Goal(steps.get(i), progress.get(i)));
      }
    }
    List<DroneOutcome> drones = snapshot.drones().stream()
        .map(d -> outcomeOf(d, snapshot.events())).toList();
    Verdict verdict;
    String reason;
    if (goals.isEmpty()) {
      verdict = Verdict.OPEN;
      reason = "This run has no goal to check: see how each drone did below.";
    } else {
      Goal missed = goals.stream().filter(g -> !g.met()).findFirst().orElse(null);
      verdict = missed == null ? Verdict.SUCCESS : Verdict.FAILED;
      reason = missed == null ? "Every goal was met." : "Missed: " + missed.text();
    }
    return new MissionSummary(verdict, reason, goals, drones);
  }

  /**
   * Tells how one drone's run ended, from its snapshot and the event log.
   *
   * @param d the drone's last snapshot
   * @param events the run's event log
   * @return the outcome
   */
  static DroneOutcome outcomeOf(DroneSnapshot d, List<FlightEvent> events) {
    ParcelFate parcel = ParcelFate.NONE;
    boolean sentHome = false;
    int zones = 0;
    for (FlightEvent e : events) {
      if (!e.droneId().equals(d.id())) {
        continue;
      }
      switch (e.kind()) {
        case PAYLOAD_PICKED_UP -> parcel = ParcelFate.CARRIED;
        case PAYLOAD_DROPPED -> parcel = ParcelFate.DELIVERED;
        case PAYLOAD_REFUSED -> parcel = ParcelFate.REFUSED;
        case RETURN_HOME -> sentHome = true;
        case ZONE_ENTERED -> zones++;
        default -> { }
      }
    }
    if (parcel == ParcelFate.NONE && d.payload() > 0) {
      parcel = ParcelFate.CARRIED; // it set off loaded
    }
    return new DroneOutcome(d.id(), parcel, sentHome, d.batteryLevel(), d.crashed(), zones);
  }
}
