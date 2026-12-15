package dronesimulation.model.missions;

import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.NullFlightController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Loads a payload onto a drone standing on the ground, such as a parcel at a shop. It completes
 * as soon as it starts.
 *
 * <p>A drone takes the payload only if it can still fly with it: loaded, it must weigh at most
 * {@link #MAX_LOAD_SHARE} of its maximum thrust, which leaves the rest to climb, steer and fight
 * the wind. A heavier payload is refused: the drone stays on the ground without it, and the
 * mission runner flies the step's plan for a refusal instead of the rest of the mission, such as
 * a flight home; with no such plan the mission ends there.
 */
public final class PickUpPayloadStep implements MissionStep {

  /**
   * The largest share of its maximum thrust a drone may need just to hover with the payload.
   */
  public static final double MAX_LOAD_SHARE = 0.8;

  private final Payload payload;
  private final List<MissionStep> ifRefused;
  private String refusal;
  private boolean done;

  /**
   * Creates the step.
   *
   * @param payload what to load, not {@code null}
   * @throws NullPointerException if the payload is {@code null}
   */
  public PickUpPayloadStep(Payload payload) {
    this(payload, List.of());
  }

  /**
   * Creates the step with what to fly instead if the payload is refused.
   *
   * @param payload what to load, not {@code null}
   * @param ifRefused the steps to fly instead of the rest of the mission if the payload is too
   *     heavy, such as a take-off and a flight home; empty to end the mission there
   * @throws NullPointerException if the payload, the list or one of its steps is {@code null}
   */
  public PickUpPayloadStep(Payload payload, List<MissionStep> ifRefused) {
    this.payload = Objects.requireNonNull(payload, "payload must not be null");
    this.ifRefused = List.copyOf(ifRefused);
  }

  /**
   * Returns the payload this step loads.
   *
   * @return the payload
   */
  public Payload getPayload() {
    return payload;
  }

  /**
   * Returns the heaviest payload a drone can take, in kg: what brings its weight to
   * {@link #MAX_LOAD_SHARE} of its maximum thrust. It is 0 if the drone is already too heavy.
   *
   * @param drone the drone, not {@code null}
   * @return the heaviest payload it can fly with, in kg
   */
  public static double heaviestFor(Drone drone) {
    double most = MAX_LOAD_SHARE * drone.getMaxThrust() / PhysicsConstants.GRAVITY
        - drone.getMass();
    return Math.max(0, most);
  }

  /**
   * Tells whether a drone can fly with this step's payload.
   *
   * @param drone the drone, not {@code null}
   * @return {@code true} if the payload is no heavier than {@link #heaviestFor the most it can
   *     take}
   */
  public boolean canLift(Drone drone) {
    return payload.mass() <= heaviestFor(drone);
  }

  /**
   * {@inheritDoc}
   *
   * @return {@code true} if the drone carries nothing yet and is not a plane, which cannot stand
   *     still to be loaded; a payload too heavy for it is refused when the step runs instead
   */
  @Override
  public boolean isValidFor(Drone drone) {
    return drone.getPayload().isEmpty() && !Planes.isPlane(drone);
  }

  /**
   * Loads the payload, or refuses it if it is too heavy.
   *
   * @throws IllegalStateException if the drone is not on the ground or already carries a payload
   */
  @Override
  public void start(Drone drone) {
    done = true;
    if (!canLift(drone)) {
      refusal = String.format(Locale.ROOT,
          "%.2f kg is too heavy: loaded it would need %.0f %% of its thrust just to hover;"
              + " it can take at most %.2f kg",
          payload.mass(), 100 * (drone.getMass() + payload.mass()) * PhysicsConstants.GRAVITY
              / drone.getMaxThrust(), heaviestFor(drone));
      return;
    }
    refusal = null;
    drone.attachPayload(payload);
  }

  @Override
  public void execute(Drone drone, double dt) {
    // the loading happens in start
  }

  @Override
  public boolean isComplete(Drone drone) {
    return done;
  }

  /**
   * Tells why the drone refused the payload, once the step has run.
   *
   * @return the reason, or empty if it took the payload or the step has not run
   */
  public Optional<String> getRefusal() {
    return Optional.ofNullable(refusal);
  }

  /**
   * Returns what to fly instead of the rest of the mission if the payload is refused.
   *
   * @return the steps, or empty to end the mission
   */
  public List<MissionStep> getIfRefused() {
    return ifRefused;
  }

  @Override
  public MissionStep copy() {
    return new PickUpPayloadStep(payload, ifRefused.stream().map(MissionStep::copy).toList());
  }

  /**
   * {@inheritDoc}
   *
   * @return the null controller: the drone stands on the ground while it is loaded
   */
  @Override
  public FlightController controller() {
    return NullFlightController.INSTANCE;
  }
}
