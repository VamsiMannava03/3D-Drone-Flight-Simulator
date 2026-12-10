package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Tests for {@link CameraFrame}. */
public class CameraFrameTest {

  private static final double EPS = 1e-9;

  /** A camera 10 m south of the origin, looking north at it. */
  private static CameraFrame lookingNorth() {
    return new CameraFrame(new double[] {0, -10, 0}, new double[] {0, 0, 0});
  }

  @Test
  public void theTargetLandsInTheMiddleOfTheImage() {
    assertArrayEquals(new double[] {150, 100},
        lookingNorth().project(new double[] {0, 0, 0}, 90, 300, 200), EPS);
  }

  @Test
  public void eastIsRightAndUpIsUpOnScreen() {
    // with a 90 degree field of view on a 200 px tall image the focal length is 100 px
    CameraFrame frame = lookingNorth();
    assertArrayEquals(new double[] {160, 100},
        frame.project(new double[] {1, 0, 0}, 90, 300, 200), 1e-6);
    assertArrayEquals(new double[] {150, 90},
        frame.project(new double[] {0, 0, 1}, 90, 300, 200), 1e-6);
  }

  @Test
  public void pointsBehindTheCameraAreNotProjected() {
    assertNull(lookingNorth().project(new double[] {0, -20, 0}, 90, 300, 200));
    assertNull(lookingNorth().project(new double[] {0, -10, 0}, 90, 300, 200));
  }

  @Test
  public void theMatrixHoldsRightDownForwardAndTheEye() {
    float[] m = lookingNorth().matrix();
    assertArrayEquals(new float[] {1, 0, 0, 0, 0, 0, -1, 0, 0, 1, 0, 0, 0, -10, 0, 1}, m, 1e-6f);
  }

  @Test
  public void aCameraLookingStraightDownStillHasARightAxis() {
    CameraFrame down = new CameraFrame(new double[] {0, 0, 10}, new double[] {0, 0, 0});
    float[] m = down.matrix();
    assertArrayEquals(new float[] {1, 0, 0, 0}, java.util.Arrays.copyOfRange(m, 0, 4), 1e-6f);
    assertArrayEquals(new double[] {160, 100},
        down.project(new double[] {1, 0, 0}, 90, 300, 200), 1e-6);
  }
}
