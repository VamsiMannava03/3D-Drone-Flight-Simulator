package dronesimulation.model.drones;

/**
 * The drone is back on the ground after a flight. It can take off again or crash.
 */
final class LandedState extends AbstractDroneState {

  /** The single shared instance. */
  static final LandedState INSTANCE = new LandedState();

  private LandedState() {
    // use INSTANCE
  }

  @Override
  public String name() {
    return "LANDED";
  }

  @Override
  public DroneState takeOff() {
    return TakingOffState.INSTANCE;
  }
}
