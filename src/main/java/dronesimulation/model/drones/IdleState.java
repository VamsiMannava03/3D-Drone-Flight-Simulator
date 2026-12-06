package dronesimulation.model.drones;

/**
 * The drone is on the ground before its first flight. It can take off or crash.
 */
final class IdleState extends AbstractDroneState {

  /** The single shared instance. */
  static final IdleState INSTANCE = new IdleState();

  private IdleState() {
    // use INSTANCE
  }

  @Override
  public String name() {
    return "IDLE";
  }

  @Override
  public DroneState takeOff() {
    return TakingOffState.INSTANCE;
  }
}
