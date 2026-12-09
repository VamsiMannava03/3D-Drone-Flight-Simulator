package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Tests for {@link CameraFrame#pointOnPlane}, the opposite of projecting. */
public class CameraFrameTest {

  private static final double FOV = 50;
  private static final CameraFrame CAMERA =
      new CameraFrame(new double[] {-60, -40, 50}, new double[] {10, 5, 0});

  @Test
  public void aProjectedPointIsFoundAgain() {
    for (double[] point : new double[][] {{10, 5, 0}, {-20, 30, 0}, {40, -10, 15}}) {
      double[] pixel = CAMERA.project(point, FOV, 1200, 800);

      double[] back = CAMERA.pointOnPlane(pixel[0], pixel[1], FOV, 1200, 800, point[2]);

      assertArrayEquals(point, back, 1e-6);
    }
  }

  @Test
  public void theMiddleOfTheViewLooksAtTheTarget() {
    assertArrayEquals(new double[] {10, 5, 0}, CAMERA.pointOnPlane(600, 400, FOV, 1200, 800, 0),
        1e-6);
  }

  @Test
  public void aPlaneTheLineOfSightNeverMeetsIsNotHit() {
    CameraFrame level = new CameraFrame(new double[] {0, 0, 10}, new double[] {100, 0, 10});

    assertNull(level.pointOnPlane(600, 100, FOV, 1200, 800, 0), "looking above the horizon");
    assertNull(level.pointOnPlane(600, 400, FOV, 1200, 800, 0), "looking level");
  }
}
