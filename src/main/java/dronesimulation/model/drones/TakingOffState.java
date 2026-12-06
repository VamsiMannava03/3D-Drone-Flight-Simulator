package dronesimulation.model.drones;

/**
 * The drone is climbing to its target altitude. It can finish the climb, land or crash.
 */
final class TakingOffState extends AbstractDroneState {

  /** The single shared instance. */
  static final TakingOffState INSTANCE = new TakingOffState();

  private TakingOffState() {
    // use INSTANCE
  }

  @Override
  public String name() {
    return "TAKING_OFF";
  }

  @Override
  public DroneState climbComplete() {
    return FlyingState.INSTANCE;
  }

  @Override
  public DroneState land() {
    return LandingState.INSTANCE;
  }
}
