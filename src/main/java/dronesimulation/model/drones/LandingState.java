package dronesimulation.model.drones;

/**
 * The drone is descending to land. It can touch down or crash.
 */
final class LandingState extends AbstractDroneState {

  /** The single shared instance. */
  static final LandingState INSTANCE = new LandingState();

  private LandingState() {
    // use INSTANCE
  }

  @Override
  public String name() {
    return "LANDING";
  }

  @Override
  public DroneState touchDown() {
    return LandedState.INSTANCE;
  }
}
