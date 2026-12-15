package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests for {@link OrbitCamera}. */
public class OrbitCameraTest {

  private static final double EPS = 1e-9;

  private static OrbitCamera camera() {
    return new OrbitCamera(new double[] {1, 2, 3}, 0, Math.toRadians(30), 20);
  }

  @Test
  public void theEyeSitsOnASphereAroundTheTarget() {
    double[] eye = camera().eye();
    double pitch = Math.toRadians(30);
    assertArrayEquals(new double[] {1 + 20 * Math.cos(pitch), 2, 3 + 20 * Math.sin(pitch)}, eye,
        EPS);
    OrbitCamera turned = new OrbitCamera(new double[] {0, 0, 0}, Math.PI / 2, 0.5, 10);
    assertEquals(0, turned.eye()[0], EPS);
    assertEquals(10 * Math.cos(0.5), turned.eye()[1], EPS);
  }

  @Test
  public void clampsPitchAndDistance() {
    OrbitCamera low = new OrbitCamera(new double[3], 0, -1, 0);
    assertEquals(OrbitCamera.MIN_PITCH, low.getPitch(), EPS);
    assertEquals(OrbitCamera.MIN_DISTANCE, low.getDistance(), EPS);
    OrbitCamera high = new OrbitCamera(new double[3], 0, 3, 1e6);
    assertEquals(OrbitCamera.MAX_PITCH, high.getPitch(), EPS);
    assertEquals(OrbitCamera.MAX_DISTANCE, high.getDistance(), EPS);
  }

  @Test
  public void orbitTurnsAndTiltsWithinTheLimits() {
    OrbitCamera camera = camera();
    camera.orbit(Math.PI, 0);
    assertEquals(1 - 20 * Math.cos(Math.toRadians(30)), camera.eye()[0], EPS);
    camera.orbit(0, 10);
    assertEquals(OrbitCamera.MAX_PITCH, camera.getPitch(), EPS);
    camera.orbit(0, -10);
    assertEquals(OrbitCamera.MIN_PITCH, camera.getPitch(), EPS);
  }

  @Test
  public void zoomScalesTheDistanceWithinTheLimits() {
    OrbitCamera camera = camera();
    camera.zoom(1);
    assertEquals(20 * 0.88, camera.getDistance(), EPS);
    camera.zoom(-1);
    assertEquals(20, camera.getDistance(), EPS);
    camera.zoom(1000);
    assertEquals(OrbitCamera.MIN_DISTANCE, camera.getDistance(), EPS);
    camera.zoom(-1000);
    assertEquals(OrbitCamera.MAX_DISTANCE, camera.getDistance(), EPS);
  }

  @Test
  public void panMovesTheTargetAcrossTheGroundAtASpeedSetByTheDistance() {
    OrbitCamera camera = camera();
    double speed = 20 * 0.0015;
    camera.pan(10, 0);
    assertArrayEquals(new double[] {1, 2 - 10 * speed, 3}, camera.target(), EPS);
    camera.pan(0, 10);
    assertArrayEquals(new double[] {1 - 10 * speed, 2 - 10 * speed, 3}, camera.target(), EPS);
  }

  @Test
  public void followEasesTheTargetTowardsAPoint() {
    OrbitCamera camera = new OrbitCamera(new double[] {0, 0, 0}, 0, 0.5, 10);
    camera.follow(new double[] {10, 0, 0}, 0.1);
    assertEquals(10 * (1 - Math.exp(-0.6)), camera.target()[0], EPS);
    for (int i = 0; i < 100; i++) {
      camera.follow(new double[] {10, 0, 0}, 0.1);
    }
    assertEquals(10, camera.target()[0], 1e-6);
  }

  @Test
  public void moveToJumpsToAPointAndDistance() {
    OrbitCamera camera = camera();
    camera.moveTo(new double[] {5, 6, 7}, 1);
    assertArrayEquals(new double[] {5, 6, 7}, camera.target(), EPS);
    assertEquals(OrbitCamera.MIN_DISTANCE, camera.getDistance(), EPS);
  }

  @Test
  public void targetReturnsACopy() {
    OrbitCamera camera = camera();
    camera.target()[0] = 99;
    assertEquals(1, camera.target()[0], EPS);
  }

  @Test
  public void theViewMatrixLooksFromTheEyeAtTheTarget() {
    OrbitCamera camera = camera();
    double[] eye = camera.eye();
    double[] t = camera.target();
    float[] view = camera.viewMatrix();
    double[] eyeInView = Mat4.transform(view, eye[0], eye[1], eye[2], 1);
    double[] targetInView = Mat4.transform(view, t[0], t[1], t[2], 1);
    assertArrayEquals(new double[] {0, 0, 0, 1}, eyeInView, 1e-5);
    assertArrayEquals(new double[] {0, 0, -20, 1}, targetInView, 1e-4);
  }

  @Test
  public void followAtALowerRateTrailsMoreSoftly() {
    OrbitCamera quick = new OrbitCamera(new double[] {0, 0, 0}, 0, 0.5, 10);
    OrbitCamera soft = new OrbitCamera(new double[] {0, 0, 0}, 0, 0.5, 10);
    quick.follow(new double[] {10, 0, 0}, 0.1, 6);
    soft.follow(new double[] {10, 0, 0}, 0.1, 3);
    assertEquals(10 * (1 - Math.exp(-0.3)), soft.target()[0], EPS);
    assertTrue(soft.target()[0] < quick.target()[0]);
  }

  @Test
  public void aGlideSettlesOnTheNewViewOverAFewFrames() {
    OrbitCamera camera = new OrbitCamera(new double[] {0, 0, 0}, 0, 0.5, 100);
    camera.glideTo(new double[] {20, 10, 5}, 40, 0.3);
    assertTrue(camera.gliding());
    camera.glide(0.1);
    double k = 1 - Math.exp(-0.1 * OrbitCamera.GLIDE_RATE);
    assertEquals(20 * k, camera.target()[0], EPS);
    assertEquals(100 + (40 - 100) * k, camera.getDistance(), EPS);
    assertEquals(0.5 + (0.3 - 0.5) * k, camera.getPitch(), EPS);
    for (int i = 0; i < 200; i++) {
      camera.glide(0.05);
    }
    assertFalse(camera.gliding());
    assertEquals(40, camera.getDistance(), 0.02);
    assertEquals(0.3, camera.getPitch(), 1e-3);
    assertEquals(10, camera.target()[1], 0.02);
  }

  @Test
  public void aGlideCanKeepTheTargetDistanceOrPitchAndStaysInTheLimits() {
    OrbitCamera camera = new OrbitCamera(new double[] {1, 2, 3}, 0, 0.5, 100);
    camera.glideTo(null, Double.NaN, Math.PI);
    for (int i = 0; i < 200; i++) {
      camera.glide(0.05);
    }
    assertArrayEquals(new double[] {1, 2, 3}, camera.target(), EPS);
    assertEquals(100, camera.getDistance(), EPS);
    assertEquals(OrbitCamera.MAX_PITCH, camera.getPitch(), 1e-3);
  }

  @Test
  public void movingTheCameraByHandStopsTheGlideItTouches() {
    OrbitCamera camera = new OrbitCamera(new double[] {0, 0, 0}, 0, 0.5, 100);
    camera.glideTo(new double[] {50, 0, 0}, 20, 0.2);
    camera.zoom(1);
    camera.orbit(0, 0.1);
    camera.pan(0, 0);
    assertFalse(camera.gliding());
    camera.glideTo(new double[] {50, 0, 0}, 20, 0.2);
    camera.moveTo(new double[] {0, 0, 0}, 30);
    assertFalse(camera.gliding());
    camera.glideTo(new double[] {50, 0, 0}, Double.NaN, Double.NaN);
    camera.follow(new double[] {0, 0, 0}, 0.1);
    assertFalse(camera.gliding());
  }
}
