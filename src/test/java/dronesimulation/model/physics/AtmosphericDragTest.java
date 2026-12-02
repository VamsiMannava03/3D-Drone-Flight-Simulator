package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link AtmosphericDrag}, including a terminal-speed accuracy check at altitude.
 */
public class AtmosphericDragTest {

  private static final double EPS = 1e-12;
  private static final double RHO = 1.2;
  private static final UniformAtmosphere AIR = new UniformAtmosphere(RHO);

  /** A flat body: three times more drag area seen from above than from the side. */
  private static final DragArea FLAT = new DragArea(0.03, 0.09);

  private static PointMass body(Vector3D position, Vector3D velocity, DragArea area) {
    PointMass body = new PointMass(1.5, position, velocity);
    body.setDragArea(area);
    return body;
  }

  @Test
  public void noDragAtRestInStillAir() {
    PointMass still = body(Vector3D.ZERO, Vector3D.ZERO, FLAT);
    assertEquals(0, new AtmosphericDrag(AIR).compute(still).magnitude(), 0);
  }

  @Test
  public void noDragWithoutADragArea() {
    PointMass bare = new PointMass(1.5, Vector3D.ZERO, new Vector3D(5, 0, -5));
    assertEquals(0, new AtmosphericDrag(AIR).compute(bare).magnitude(), 0);
  }

  @Test
  public void verticalMotionUsesTheVerticalArea() {
    PointMass falling = body(Vector3D.ZERO, new Vector3D(0, 0, -10), FLAT);
    Vector3D force = new AtmosphericDrag(AIR).compute(falling);

    // F = 0.5 * 1.2 * 0.09 * 10^2 = 5.4 N, pointing up
    assertEquals(0, force.x(), EPS);
    assertEquals(0, force.y(), EPS);
    assertEquals(5.4, force.z(), EPS);
  }

  @Test
  public void horizontalMotionUsesTheHorizontalArea() {
    PointMass flying = body(Vector3D.ZERO, new Vector3D(10, 0, 0), FLAT);
    Vector3D force = new AtmosphericDrag(AIR).compute(flying);

    // F = 0.5 * 1.2 * 0.03 * 10^2 = 1.8 N, pointing back: a third of the vertical case
    assertEquals(-1.8, force.x(), EPS);
    assertEquals(0, force.z(), EPS);
  }

  @Test
  public void flatBodyMovingDiagonallyIsSlowedMoreVertically() {
    PointMass gliding = body(Vector3D.ZERO, new Vector3D(10, 0, -10), FLAT);
    Vector3D force = new AtmosphericDrag(AIR).compute(gliding);

    // Same speed on both axes, but three times the area vertically
    assertEquals(3, force.z() / -force.x(), EPS);
  }

  @Test
  public void matchesQuadraticDragWhenTheAreaIsUniform() {
    double area = 0.16;
    double k = 0.5 * RHO * area;
    PointMass moving =
        body(new Vector3D(1, 2, 30), new Vector3D(3, -4, 12), DragArea.uniform(area));

    Vector3D atmospheric = new AtmosphericDrag(AIR).compute(moving);
    Vector3D quadratic = new QuadraticDrag(k).compute(moving);

    assertEquals(quadratic.x(), atmospheric.x(), EPS);
    assertEquals(quadratic.y(), atmospheric.y(), EPS);
    assertEquals(quadratic.z(), atmospheric.z(), EPS);
  }

  @Test
  public void thinnerAirHigherUpGivesLessDrag() {
    AtmosphericDrag drag = new AtmosphericDrag(new StandardAtmosphere());
    Vector3D velocity = new Vector3D(10, 0, 0);

    double low = drag.compute(body(Vector3D.ZERO, velocity, FLAT)).magnitude();
    double high = drag.compute(body(new Vector3D(0, 0, 1000), velocity, FLAT)).magnitude();

    assertEquals(Math.exp(-1000.0 / 8500), high / low, EPS);
  }

  @Test
  public void hoveringInWindFeelsTheSameAsFlyingInStillAir() {
    WindField east = position -> new Vector3D(5, 0, 0);
    PointMass hovering = body(Vector3D.ZERO, Vector3D.ZERO, FLAT);
    PointMass flyingWest = body(Vector3D.ZERO, new Vector3D(-5, 0, 0), FLAT);

    Vector3D inWind = new AtmosphericDrag(AIR, east).compute(hovering);
    Vector3D inStillAir = new AtmosphericDrag(AIR).compute(flyingWest);

    assertEquals(inStillAir.x(), inWind.x(), EPS);
    assertTrue(inWind.x() > 0, "the wind pushes the drone east");
  }

  @Test
  public void reachesTheHorizontalTerminalSpeedAtOneKilometre() {
    StandardAtmosphere atmosphere = new StandardAtmosphere();
    double mass = 1.5;
    double push = 2.0;
    // Pushes east and exactly cancels gravity, so it flies level at 1000 m
    PointMass drone = new PointMass(mass, new Vector3D(0, 0, 1000)) {
      @Override
      public Vector3D ownForces() {
        return new Vector3D(push, 0, mass * PhysicsConstants.GRAVITY);
      }
    };
    drone.setDragArea(FLAT);
    OwnPhysicsEngine engine =
        new OwnPhysicsEngine(List.of(new Gravity(), new AtmosphericDrag(atmosphere)));
    engine.addBody(drone);

    for (int i = 0; i < 6000; i++) {
      engine.step(PhysicsConstants.TIME_STEP);
    }

    // push = 0.5 * rho(1000) * A_h * v^2  =>  v = sqrt(2 * push / (rho(1000) * A_h))
    double terminal = Math.sqrt(2 * push / (atmosphere.densityAt(1000) * FLAT.horizontal()));
    assertEquals(terminal, drone.getVelocity().x(), terminal * 0.001);
    assertEquals(1000, drone.getPosition().z(), 1e-9);
  }

  @Test
  public void exposesItsAtmosphereAndWind() {
    WindField wind = position -> Vector3D.ZERO;
    AtmosphericDrag drag = new AtmosphericDrag(AIR, wind);

    assertSame(AIR, drag.getAtmosphere());
    assertSame(wind, drag.getWind());
    assertSame(NoWind.INSTANCE, new AtmosphericDrag(AIR).getWind());
  }

  @Test
  public void rejectsNullArguments() {
    assertThrows(NullPointerException.class, () -> new AtmosphericDrag(null));
    assertThrows(NullPointerException.class, () -> new AtmosphericDrag(AIR, null));
  }
}
