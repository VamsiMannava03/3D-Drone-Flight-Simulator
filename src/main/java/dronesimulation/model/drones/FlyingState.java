package dronesimulation.model.drones;

/**
 * The drone is in the air. It can land or crash.
 */
final class FlyingState extends AbstractDroneState {

  /** The single shared instance. */
  static final FlyingState INSTANCE = new FlyingState();

  private FlyingState() {
    // use INSTANCE
  }

  @Override
  public String name() {
    return "FLYING";
  }

  @Override
  public DroneState land() {
    return LandingState.INSTANCE;
  }
}
