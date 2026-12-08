package dronesimulation.model.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link GroundContactEngine}: touchdown speeds, the ground plane, take-off and the
 * wrapped engine.
 */
public class GroundContactEngineTest {

  private static final double DT = PhysicsConstants.TIME_STEP;
  private static final double G = PhysicsConstants.GRAVITY;
  private static final double MASS = 1.5;
  private static final double MAX_THRUST = 30;

  /** A point mass that pushes straight up and remembers every ground report. */
  private static class RecordingBody extends PointMass {
    final List<Double> reports = new ArrayList<>();
    private final double throttle;

    RecordingBody(Vector3D position, Vector3D velocity, double throttle) {
      super(MASS, position, velocity);
      this.throttle = throttle;
    }

    RecordingBody(Vector3D position) {
      this(position, Vector3D.ZERO, 0);
    }

    @Override
    public Vector3D ownForces() {
      return Vector3D.UP.scale(throttle * MAX_THRUST);
    }

    @Override
    public void onGroundContact(double verticalSpeed) {
      reports.add(verticalSpeed);
    }
  }

  private static GroundContactEngine withGravity() {
    return new GroundContactEngine(new OwnPhysicsEngine(List.of(new Gravity())));
  }

  /** Steps until the body reports its first contact and returns that speed. */
  private static double dropUntilContact(GroundContactEngine engine, RecordingBody body) {
    double heightBefore = body.getPosition().z();
    for (int i = 0; i < 10_000 && body.reports.isEmpty(); i++) {
      heightBefore = body.getPosition().z();
      engine.step(DT);
    }
    assertTrue(heightBefore > 0, "the body was still in the air before the reporting step");
    assertEquals(1, body.reports.size(), "exactly one report in the touchdown step");
    return body.reports.get(0);
  }

  @Test
  public void aFallingBodyReportsItsImpactSpeed() {
    GroundContactEngine engine = withGravity();
    RecordingBody body = new RecordingBody(new Vector3D(0, 0, 5));
    engine.addBody(body);

    double speed = dropUntilContact(engine, body);

    // Free fall from 5 m hits at sqrt(2 g h) = 9.90 m/s; the integrator stays within g * dt of it
    assertEquals(Math.sqrt(2 * G * 5), speed, G * DT);
    assertEquals(9.9081, speed, 1e-4); // the integrator's own value, step 101
  }

  @Test
  public void dropHeightsAroundTheLandingLimitReportSpeedsOnEachSide() {
    // FR6: at or below 3 m/s is a landing; free fall reaches 3 m/s from 9 / (2 g) = 0.459 m
    RecordingBody low = new RecordingBody(new Vector3D(0, 0, 0.40));
    RecordingBody high = new RecordingBody(new Vector3D(5, 0, 0.50));
    GroundContactEngine first = withGravity();
    GroundContactEngine second = withGravity();
    first.addBody(low);
    second.addBody(high);

    double soft = dropUntilContact(first, low);
    double hard = dropUntilContact(second, high);

    assertEquals(Math.sqrt(2 * G * 0.40), soft, G * DT);
    assertEquals(Math.sqrt(2 * G * 0.50), hard, G * DT);
    assertTrue(soft < 3, "0.40 m drop is soft: " + soft);
    assertTrue(hard > 3, "0.50 m drop is hard: " + hard);
  }

  @Test
  public void aContactPutsTheBodyOnTheGroundAndStopsIt() {
    GroundContactEngine engine = withGravity();
    RecordingBody body = new RecordingBody(new Vector3D(1, 2, 0.01), new Vector3D(3, 0, -2), 0);
    engine.addBody(body);

    engine.step(DT);

    // It moved 3 * 0.01 m east, then the ground stopped it at z = 0
    assertEquals(1.03, body.getPosition().x(), 1e-12);
    assertEquals(2, body.getPosition().y(), 0);
    assertEquals(0, body.getPosition().z(), 0);
    assertEquals(Vector3D.ZERO, body.getVelocity());
    assertEquals(1, body.reports.size());
    assertEquals(2 + G * DT, body.reports.get(0), 1e-12);
  }

  @Test
  public void aBodyRestingOnTheGroundStaysThere() {
    GroundContactEngine engine = withGravity();
    RecordingBody body = new RecordingBody(new Vector3D(4, 5, 0));
    engine.addBody(body);

    for (int i = 0; i < 100; i++) {
      engine.step(DT);
    }

    assertEquals(new Vector3D(4, 5, 0), body.getPosition());
    assertEquals(Vector3D.ZERO, body.getVelocity());
    // Its weight pushes it into the ground every step, at the speed of one step of free fall
    assertEquals(100, body.reports.size());
    for (double report : body.reports) {
      assertEquals(G * DT, report, 1e-12);
    }
  }

  @Test
  public void takingOffFromTheGroundIsNotAContact() {
    GroundContactEngine engine = withGravity();
    RecordingBody body = new RecordingBody(Vector3D.ZERO, Vector3D.ZERO, 1.0);
    engine.addBody(body);

    engine.step(DT);

    assertTrue(body.getPosition().z() > 0, "full throttle leaves the ground");
    assertTrue(body.reports.isEmpty());
  }

  @Test
  public void thrustBelowWeightKeepsTheBodyOnTheGround() {
    // A drone whose take-off was aborted before it left the ground is still reported
    GroundContactEngine engine = withGravity();
    RecordingBody body = new RecordingBody(Vector3D.ZERO, Vector3D.ZERO, 0.3);
    engine.addBody(body);

    engine.step(DT);

    assertEquals(Vector3D.ZERO, body.getPosition());
    assertEquals(Vector3D.ZERO, body.getVelocity());
    double pushDown = (G - 0.3 * MAX_THRUST / MASS) * DT; // 0.0381 m/s
    assertEquals(1, body.reports.size());
    assertEquals(pushDown, body.reports.get(0), 1e-12);
  }

  @Test
  public void aBodyBelowTheGroundMovingUpIsLiftedOutWithoutAReport() {
    GroundContactEngine engine = new GroundContactEngine(new OwnPhysicsEngine(List.of()));
    RecordingBody body = new RecordingBody(new Vector3D(0, 0, -1), new Vector3D(0, 0, 2), 0);
    engine.addBody(body);

    engine.step(DT);

    assertEquals(new Vector3D(0, 0, 0), body.getPosition());
    assertEquals(new Vector3D(0, 0, 2), body.getVelocity());
    assertTrue(body.reports.isEmpty());
  }

  @Test
  public void inactiveBodiesAreLeftAlone() {
    GroundContactEngine engine = withGravity();
    RecordingBody parked = new RecordingBody(new Vector3D(0, 0, -1), new Vector3D(0, 0, -5), 0) {
      @Override
      public boolean isActive() {
        return false;
      }
    };
    engine.addBody(parked);

    engine.step(DT);

    assertEquals(new Vector3D(0, 0, -1), parked.getPosition());
    assertEquals(new Vector3D(0, 0, -5), parked.getVelocity());
    assertTrue(parked.reports.isEmpty());
  }

  @Test
  public void reportsComeAfterEveryBodyIsOnTheGround() {
    GroundContactEngine engine = withGravity();
    List<String> log = new ArrayList<>();
    // All start 0.5 mm up, so one step of free fall (0.98 mm) takes them below the ground
    RecordingBody second = loggingBody("second", 9, log);
    RecordingBody third = loggingBody("third", 18, log);
    RecordingBody first = new RecordingBody(new Vector3D(0, 0, 0.0005)) {
      @Override
      public void onGroundContact(double verticalSpeed) {
        log.add("first sees second at z = " + second.getPosition().z());
      }
    };
    engine.addBody(first);
    engine.addBody(second);
    engine.addBody(third);

    engine.step(DT);

    // The first body is told only after the others were already put back on the ground, and
    // bodies are told in the order they were added
    assertEquals(List.of("first sees second at z = 0.0", "second", "third"), log);
  }

  private static RecordingBody loggingBody(String name, double x, List<String> log) {
    return new RecordingBody(new Vector3D(x, 0, 0.0005)) {
      @Override
      public void onGroundContact(double verticalSpeed) {
        log.add(name);
      }
    };
  }

  @Test
  public void aBodyEndingExactlyOnTheGroundWhileMovingDownIsReported() {
    GroundContactEngine engine = new GroundContactEngine(new OwnPhysicsEngine(List.of()));
    RecordingBody body = new RecordingBody(new Vector3D(0, 0, 0.01), new Vector3D(0, 0, -1), 0);
    engine.addBody(body);

    engine.step(DT); // 0.01 - 1 * 0.01 is exactly 0.0

    assertEquals(Vector3D.ZERO, body.getPosition());
    assertEquals(List.of(1.0), body.reports);
  }

  @Test
  public void aBodyOnTheGroundThatIsNotMovingDownIsNotReported() {
    GroundContactEngine engine = new GroundContactEngine(new OwnPhysicsEngine(List.of()));
    RecordingBody body = new RecordingBody(new Vector3D(0, 0, -0.5));
    engine.addBody(body);

    engine.step(DT);

    assertEquals(Vector3D.ZERO, body.getPosition());
    assertEquals(Vector3D.ZERO, body.getVelocity());
    assertTrue(body.reports.isEmpty(), "a speed of 0 is never reported");
  }

  @Test
  public void aBodyRemovedByAnEarlierReportIsStillToldAboutItsOwnContact() {
    GroundContactEngine engine = withGravity();
    RecordingBody removed = new RecordingBody(new Vector3D(5, 0, 0.0005));
    RecordingBody remover = new RecordingBody(new Vector3D(0, 0, 0.0005)) {
      @Override
      public void onGroundContact(double verticalSpeed) {
        engine.removeBody(removed);
      }
    };
    engine.addBody(remover);
    engine.addBody(removed);

    engine.step(DT);

    assertEquals(List.of(remover), engine.getBodies());
    assertEquals(1, removed.reports.size());
  }

  @Test
  public void aPlainPointMassJustStopsOnTheGround() {
    GroundContactEngine engine = withGravity();
    PointMass payload = new PointMass(0.2, new Vector3D(0, 0, 1));
    engine.addBody(payload);

    for (int i = 0; i < 200; i++) {
      engine.step(DT);
    }

    assertEquals(Vector3D.ZERO, payload.getPosition());
    assertEquals(Vector3D.ZERO, payload.getVelocity());
  }

  @Test
  public void bodiesAreKeptByTheWrappedEngine() {
    OwnPhysicsEngine inner = new OwnPhysicsEngine(List.of());
    GroundContactEngine engine = new GroundContactEngine(inner);
    PointMass a = new PointMass(1, Vector3D.ZERO);
    PointMass b = new PointMass(1, Vector3D.ZERO);

    engine.addBody(a);
    engine.addBody(b);

    assertEquals(List.of(a, b), inner.getBodies());
    assertEquals(List.of(a, b), engine.getBodies());
    assertTrue(engine.removeBody(a));
    assertFalse(engine.removeBody(a));
    assertEquals(List.of(b), inner.getBodies());
  }

  @Test
  public void rejectsAMissingEngineAndAnInvalidStep() {
    assertThrows(NullPointerException.class, () -> new GroundContactEngine(null));

    GroundContactEngine engine = withGravity();
    RecordingBody body = new RecordingBody(new Vector3D(0, 0, -1));
    engine.addBody(body);
    assertThrows(IllegalArgumentException.class, () -> engine.step(0));
    assertThrows(IllegalArgumentException.class, () -> engine.step(Double.NaN));
    // A rejected step changes nothing
    assertEquals(new Vector3D(0, 0, -1), body.getPosition());
    assertTrue(body.reports.isEmpty());
  }
}
