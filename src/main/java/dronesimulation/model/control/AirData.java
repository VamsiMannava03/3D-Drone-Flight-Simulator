package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.physics.Atmosphere;
import dronesimulation.model.physics.NoWind;
import dronesimulation.model.physics.StandardAtmosphere;
import dronesimulation.model.physics.WindField;
import java.util.Objects;

/**
 * What a fixed-wing drone's air-data sensors tell its autopilot: the air density and the wind
 * where the drone is.
 *
 * <p>A wing flies on its airspeed, not its ground speed, so a fixed-wing controller must know the
 * air it moves through, as a real autopilot does from its pitot tube. These are ideal sensors:
 * pass the same atmosphere and wind the physics uses. With no air data ({@link #CALM}) in a real
 * wind, the controller mistakes its ground speed for its airspeed and can stall.
 *
 * @param atmosphere the atmosphere that gives the density, not {@code null}
 * @param wind the wind, not {@code null}
 */
public record AirData(Atmosphere atmosphere, WindField wind) {

  /** Standard atmosphere and no wind: what a controller assumes without air data. */
  public static final AirData CALM = new AirData(new StandardAtmosphere(), NoWind.INSTANCE);

  /**
   * Creates air data.
   *
   * @throws NullPointerException if the atmosphere or the wind is {@code null}
   */
  public AirData {
    Objects.requireNonNull(atmosphere, "atmosphere must not be null");
    Objects.requireNonNull(wind, "wind must not be null");
  }

  /**
   * Returns the drone's velocity through the air: its velocity minus the wind where it is.
   *
   * @param drone the drone, not {@code null}
   * @return the air velocity in m/s
   */
  public Vector3D airVelocity(Drone drone) {
    return drone.getVelocity().subtract(wind.airVelocityAt(drone.getPosition()));
  }

  /**
   * Returns the air density at a position.
   *
   * @param position the position in metres, not {@code null}
   * @return the density in kg/m³
   */
  public double density(Vector3D position) {
    return atmosphere.densityAt(position.z());
  }
}
