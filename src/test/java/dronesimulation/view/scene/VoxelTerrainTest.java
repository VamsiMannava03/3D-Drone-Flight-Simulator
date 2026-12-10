package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for {@link VoxelTerrain}. */
public class VoxelTerrainTest {

  @Test
  public void blocksGrowWithDistanceFromTheTown() {
    assertEquals(0, VoxelTerrain.zone(0, 0));
    assertEquals(0, VoxelTerrain.zone(-479, 479));
    assertEquals(1, VoxelTerrain.zone(480, 0));
    assertEquals(1, VoxelTerrain.zone(0, -1439));
    assertEquals(2, VoxelTerrain.zone(1440, 2000));
    assertEquals(VoxelTerrain.INNER_CELL, VoxelTerrain.cellSize(0));
    assertEquals(VoxelTerrain.MIDDLE_CELL, VoxelTerrain.cellSize(1));
    assertEquals(VoxelTerrain.OUTER_CELL, VoxelTerrain.cellSize(2));
  }

  @Test
  public void theTownStandsOnFlatBlocksAtGroundLevel() {
    assertEquals(0, VoxelTerrain.blockTop(0, 0));
    assertEquals(0, VoxelTerrain.blockTop(30, 10));
    assertEquals(0, VoxelTerrain.blockTop(-200, 150));
  }

  @Test
  public void everyPointOfABlockHasTheSameTop() {
    double top = VoxelTerrain.blockTop(600.5, 700.5);
    assertEquals(top, VoxelTerrain.blockTop(600 + VoxelTerrain.MIDDLE_CELL - 0.5, 700.5));
    assertEquals(top, VoxelTerrain.blockTop(600.5, 700 + VoxelTerrain.MIDDLE_CELL - 0.5));
  }

  @Test
  public void heightsAreWholeSteps() {
    for (double x = -2900; x < 2900; x += 173) {
      for (double y = -2900; y < 2900; y += 211) {
        double top = VoxelTerrain.blockTop(x, y);
        if (top == VoxelTerrain.RIVER_BED) {
          continue;
        }
        double step = VoxelTerrain.STEPS[VoxelTerrain.zone(x, y)];
        assertEquals(0, Math.IEEEremainder(top, step), 1e-9, "at " + x + ", " + y);
      }
    }
  }

  @Test
  public void theRiverIsUnderWaterAllTheWayToTheEdge() {
    for (double y = -2950; y < 2950; y += 50) {
      double x = Landscape.riverCentreX(y);
      assertTrue(VoxelTerrain.underWater(x, y), "the river at y = " + y);
    }
    assertTrue(!VoxelTerrain.underWater(0, 0), "the town is dry");
  }

  @Test
  public void theWaterIsFlatAtWaterLevelAndRunsTheLengthOfTheLand() {
    MeshBuilder water = VoxelTerrain.water();
    assertWellFormed(water);
    double[] z = Meshes.range(water, 2);
    assertEquals(Landscape.WATER_LEVEL, z[0], 1e-6);
    assertEquals(Landscape.WATER_LEVEL, z[1], 1e-6);
    double[] y = Meshes.range(water, 1);
    assertTrue(y[0] <= -2900 && y[1] >= 2900, "from " + y[0] + " to " + y[1]);
  }

  @Test
  public void theGroundHasGrassTopsEarthSidesAndRock() {
    Map<Integer, MeshBuilder> meshes = VoxelTerrain.ground().meshes();
    for (MeshBuilder mesh : meshes.values()) {
      assertWellFormed(mesh);
    }
    assertTrue(meshes.containsKey(TownBuilder.FIELD), "the fields around town");
    assertTrue(meshes.containsKey(TownBuilder.DIRT), "earth on the sides of the steps");
    // the mountains are far off, so their rock is seen through the haze
    boolean rock = false;
    for (int step = 0; step < Haze.steps(); step++) {
      rock |= meshes.containsKey(Haze.apply(TownBuilder.ROCK, step));
    }
    assertTrue(rock, "the mountains");
    double[] x = Meshes.range(meshes.get(TownBuilder.FIELD), 0);
    assertTrue(x[0] >= -TownBuilder.TERRAIN_HALF_SIZE && x[1] <= TownBuilder.TERRAIN_HALF_SIZE);
  }

  @Test
  public void soilAndShadesFollowTheTop() {
    assertEquals(TownBuilder.DIRT, VoxelTerrain.soilUnder(TownBuilder.GRASS));
    assertEquals(TownBuilder.DIRT, VoxelTerrain.soilUnder(TownBuilder.FIELD));
    assertEquals(TownBuilder.ROCK, VoxelTerrain.soilUnder(TownBuilder.SNOW));
    assertEquals(TownBuilder.SAND, VoxelTerrain.soilUnder(TownBuilder.SAND));
    assertEquals(0x808080, VoxelTerrain.shaded(0x808080, 0));
    assertTrue(VoxelTerrain.shaded(0x808080, 1) < 0x808080, "a darker shade");
    assertTrue(VoxelTerrain.shaded(0x808080, 2) > 0x808080, "a lighter shade");
    assertEquals(0xFFFFFF, VoxelTerrain.shaded(0xFFFFFF, 2), "never past white");
  }
}
