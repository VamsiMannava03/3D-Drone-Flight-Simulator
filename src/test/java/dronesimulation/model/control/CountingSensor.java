package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.sensors.Sensor;

/** A sensor for tests that passes readings through from another sensor and counts them. */
final class CountingSensor implements Sensor {

  private final Sensor sensor;
  private int reads;

  CountingSensor(Sensor sensor) {
    this.sensor = sensor;
  }

  int reads() {
    return reads;
  }

  @Override
  public Vector3D read(Drone drone) {
    reads++;
    return sensor.read(drone);
  }
}
