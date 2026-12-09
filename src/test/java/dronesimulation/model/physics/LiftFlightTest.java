package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Flights on the real engine with gravity, drag and {@link LiftForce} together: a glider settles
 * on the glide path its lift-to-drag ratio predicts, and a wing past its stall angle sinks where
 * one just below it climbs.
 */
public class LiftFlightTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final double RHO = 1.225;
  private static final Atmosphere AIR = new UniformAtmosphere(RHO);
  private static final Wing WING = new Wing(0.30, 6, Math.toRadians(14), 0.8);
  private static final double MASS = 2;
  /** Parasitic drag area, {@code C_D0 * S}: 0.04 * 0.30 m², the same seen from every side. */
  private static final double DRAG_AREA = 0.012;

  /**
   * A 2 kg plane that holds its nose a fixed angle above its flight path, wings level, and may
   * push along its nose with a fixed thrust.
   */
  private static final class FixedAnglePlane extends PointMass {
    private final double angleOfAttack;
    private final double thrust;

    FixedAnglePlane(Vector3D position, Vector3D velocity, double degrees, double thrust) {
      super(MASS, position, velocity);
      this.angleOfAttack = Math.toRadians(degrees);
      this.thrust = thrust;
      setDragArea(DragArea.uniform(DRAG_AREA));
    }

    @Override
    public Wing getWing() {
      return WING;
    }

    @Override
    public Vector3D getNoseDirection() {
      Vector3D flow = getVelocity().normalize();
      Vector3D up = Vector3D.UP.subtract(flow.scale(flow.z())).normalize();
      return flow.scale(Math.cos(angleOfAttack)).add(up.scale(Math.sin(angleOfAttack)));
    }

    @Override
    public Vector3D ownForces() {
      return getNoseDirection().scale(thrust);
    }
  }

  private static void fly(PhysicsBody plane, double seconds) {
    OwnPhysicsEngine engine = new OwnPhysicsEngine(
        List.of(new Gravity(), new AtmosphericDrag(AIR), new LiftForce(AIR)));
    engine.addBody(plane);
    for (int i = 0; i < Math.round(seconds / DT); i++) {
      engine.step(DT);
    }
  }

  private static double descentAngle(Vector3D velocity) {
    return Math.atan2(-velocity.z(), Math.hypot(velocity.x(), velocity.y()));
  }

  /** The textbook glide at 5 degrees: tan(gamma) = C_D / C_L and lift = m g cos(gamma). */
  private static final double LIFT = WING.liftSlope() * Math.toRadians(5);
  private static final double DRAG = DRAG_AREA / WING.area() + WING.inducedDragCoefficient(LIFT);
  private static final double GAMMA = Math.atan(DRAG / LIFT);
  private static final double SPEED =
      Math.sqrt(2 * MASS * PhysicsConstants.GRAVITY * Math.cos(GAMMA) / (RHO * WING.area() * LIFT));

  @Test
  public void aGliderOnItsTextbookGlidePathStaysOnIt() {
    // L/D = 8.03: 7.10 degrees down at 16.05 m/s
    assertEquals(8.03, LIFT / DRAG, 0.01);
    assertEquals(7.10, Math.toDegrees(GAMMA), 0.01);
    assertEquals(16.05, SPEED, 0.01);
    Vector3D onPath = new Vector3D(Math.cos(GAMMA), 0, -Math.sin(GAMMA)).scale(SPEED);
    FixedAnglePlane glider = new FixedAnglePlane(new Vector3D(0, 0, 500), onPath, 5, 0);

    fly(glider, 20);

    assertEquals(SPEED, glider.getVelocity().magnitude(), 1e-6);
    assertEquals(GAMMA, descentAngle(glider.getVelocity()), 1e-7);
    assertEquals(500 - 20 * SPEED * Math.sin(GAMMA), glider.getPosition().z(), 1e-3);
  }

  @Test
  public void aGliderStartedOffItsGlidePathSettlesOnIt() {
    FixedAnglePlane glider =
        new FixedAnglePlane(new Vector3D(0, 0, 500), new Vector3D(12, 0, 0), 5, 0);

    fly(glider, 60);

    // within 1 percent of 16.05 m/s and 0.2 degrees of 7.10 degrees down
    assertEquals(16.05, glider.getVelocity().magnitude(), 0.16);
    assertEquals(7.10, Math.toDegrees(descentAngle(glider.getVelocity())), 0.2);
  }

  /** The thrust along the nose that balances the drag in level flight at 15 m/s. */
  private static double levelThrust(double angleOfAttack) {
    double lift = WING.liftSlope() * angleOfAttack;
    double drag = DRAG_AREA / WING.area() + WING.inducedDragCoefficient(lift);
    return 0.5 * RHO * 15 * 15 * WING.area() * drag / Math.cos(angleOfAttack);
  }

  /** Lift plus the thrust's upward part, minus the weight, in level flight at 15 m/s. */
  private static double extraLift(double angleOfAttack) {
    double lift = 0.5 * RHO * 15 * 15 * WING.area() * WING.liftSlope() * angleOfAttack;
    return lift + levelThrust(angleOfAttack) * Math.sin(angleOfAttack)
        - MASS * PhysicsConstants.GRAVITY;
  }

  @Test
  public void aPoweredPlaneTrimmedForLevelFlightHoldsItsHeight() {
    double low = 0;
    double high = WING.stallAngle();
    for (int i = 0; i < 100; i++) {
      double middle = (low + high) / 2;
      if (extraLift(middle) > 0) {
        high = middle;
      } else {
        low = middle;
      }
    }
    double angleOfAttack = (low + high) / 2;
    double thrust = levelThrust(angleOfAttack);
    // 5.70 degrees and 2.27 N (throttle 0.19 of a 12 N motor)
    assertEquals(5.704, Math.toDegrees(angleOfAttack), 0.001);
    assertEquals(2.268, thrust, 0.001);
    FixedAnglePlane plane = new FixedAnglePlane(new Vector3D(0, 0, 100),
        new Vector3D(15, 0, 0), Math.toDegrees(angleOfAttack), thrust);

    fly(plane, 10);

    assertEquals(100, plane.getPosition().z(), 0.1);
    assertEquals(15, plane.getVelocity().magnitude(), 0.01);
  }

  @Test
  public void pastTheStallAngleAPlaneSinksWhereJustBelowItClimbs() {
    // at 11 m/s, 14 degrees is the stall; 3 N of thrust along the nose
    FixedAnglePlane below =
        new FixedAnglePlane(new Vector3D(0, 0, 50), new Vector3D(11, 0, 0), 13, 3);
    FixedAnglePlane stalled =
        new FixedAnglePlane(new Vector3D(0, 0, 50), new Vector3D(11, 0, 0), 15, 3);

    fly(below, 3);
    fly(stalled, 3);

    assertTrue(below.getPosition().z() > 52, "13 degrees climbs: " + below.getPosition().z());
    assertTrue(stalled.getPosition().z() < 50, "15 degrees sinks: " + stalled.getPosition().z());
  }
}
