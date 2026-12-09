package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static dronesimulation.view.scene.Meshes.range;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests for {@link DroneModels}. */
public class DroneModelsTest {

  @Test
  public void everyPartIsAWellFormedMesh() {
    for (MeshBuilder part : new MeshBuilder[] {DroneModels.quadFrame(), DroneModels.quadBody(),
        DroneModels.hexFrame(), DroneModels.hexBody(), DroneModels.rotorBlades(),
        DroneModels.rotorDisc(), DroneModels.planeBody(), DroneModels.planeDetails(),
        DroneModels.propeller()}) {
      assertTrue(assertWellFormed(part) > 0);
    }
  }

  @Test
  public void theModelsAreAboutRealDroneSize() {
    double[] quadX = range(DroneModels.quadFrame(), 0);
    assertTrue(quadX[1] - quadX[0] < 1, "a quadcopter is under a metre across");
    double[] hexX = range(DroneModels.hexFrame(), 0);
    assertTrue(hexX[1] - hexX[0] > quadX[1] - quadX[0], "a hexacopter is wider");
  }

  @Test
  public void theHexacopterHasSixEvenlySpacedMotors() {
    assertEquals(4, DroneModels.QUAD_MOTORS.length);
    assertEquals(6, DroneModels.HEX_MOTORS.length);
    for (double[] motor : DroneModels.HEX_MOTORS) {
      assertEquals(0.34, Math.hypot(motor[0], motor[1]), 1e-9);
    }
  }
}
