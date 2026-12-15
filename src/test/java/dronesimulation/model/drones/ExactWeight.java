package dronesimulation.model.drones;

import dronesimulation.model.physics.PhysicsConstants;

/** Finds masses whose weight is exactly a given force, for tests of "too heavy" boundaries. */
public final class ExactWeight {

  private ExactWeight() {
  }

  /**
   * Returns a mass whose weight, {@code mass * GRAVITY}, is exactly the given force.
   *
   * @param newtons the weight wanted
   * @return the mass, in kg
   * @throws IllegalStateException if no nearby double gives the weight exactly
   */
  public static double massWeighing(double newtons) {
    double mass = newtons / PhysicsConstants.GRAVITY;
    for (int i = 0; i < 8 && mass * PhysicsConstants.GRAVITY != newtons; i++) {
      mass = mass * PhysicsConstants.GRAVITY < newtons ? Math.nextUp(mass) : Math.nextDown(mass);
    }
    if (mass * PhysicsConstants.GRAVITY != newtons) {
      throw new IllegalStateException("No mass weighs exactly " + newtons + " N");
    }
    return mass;
  }

  /**
   * Returns a quadcopter that weighs exactly as much as its full thrust.
   *
   * @return the drone, on the ground
   */
  public static Drone quadAsHeavyAsItsThrust() {
    return new DroneBuilder(DroneType.QUADCOPTER, "q1")
        .mass(massWeighing(DroneType.QUADCOPTER.maxThrust())).build();
  }
}
