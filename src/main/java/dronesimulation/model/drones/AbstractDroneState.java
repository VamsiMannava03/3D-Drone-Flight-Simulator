package dronesimulation.model.drones;

/**
 * Base for the lifecycle states. Every transition is rejected unless a state overrides it.
 */
abstract class AbstractDroneState implements DroneState {

  @Override
  public DroneState takeOff() {
    throw reject("take off");
  }

  @Override
  public DroneState climbComplete() {
    throw reject("finish a take-off");
  }

  @Override
  public DroneState land() {
    throw reject("land");
  }

  @Override
  public DroneState touchDown() {
    throw reject("touch down");
  }

  @Override
  public DroneState crash() {
    return CrashedState.INSTANCE;
  }

  @Override
  public String toString() {
    return name();
  }

  private IllegalStateException reject(String action) {
    return new IllegalStateException("Cannot " + action + " while " + name());
  }
}
