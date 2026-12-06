package dronesimulation.model.drones;

/**
 * The drone has crashed. This is final: every action, including another crash, is rejected.
 */
final class CrashedState extends AbstractDroneState {

  /** The single shared instance. */
  static final CrashedState INSTANCE = new CrashedState();

  private CrashedState() {
    // use INSTANCE
  }

  @Override
  public String name() {
    return "CRASHED";
  }

  @Override
  public DroneState crash() {
    throw new IllegalStateException("Cannot crash while CRASHED");
  }
}
