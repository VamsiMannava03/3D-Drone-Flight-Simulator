package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static dronesimulation.view.scene.Meshes.range;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link Landscape}. */
public class LandscapeTest {

  private static final double EPS = 1e-9;

  @Test
  public void theTownIsFlatAwayFromTheRiver() {
    assertEquals(0, Landscape.heightAt(0, 0), EPS);
    assertEquals(0, Landscape.heightAt(-200, 150), EPS);
  }

  @Test
  public void theRiverBedIsDeepestOnItsCentreLine() {
    double x = Landscape.riverCentreX(40);
    assertEquals(0, Landscape.riverDistance(x, 40), EPS);
    assertEquals(-Landscape.RIVER_DEPTH, Landscape.heightAt(x, 40), EPS);
    assertEquals(0, Landscape.heightAt(x + Landscape.RIVER_BANK, 40), EPS);
  }

  @Test
  public void theWaterlineIsWhereTheChannelMeetsTheWater() {
    double x = Landscape.riverCentreX(0) + Landscape.WATERLINE;
    assertEquals(Landscape.WATER_LEVEL, Landscape.heightAt(x, 0), 1e-6);
    assertTrue(Landscape.WATERLINE > Landscape.RIVER_BED_HALF_WIDTH);
    assertTrue(Landscape.WATERLINE < Landscape.RIVER_BANK);
  }

  @Test
  public void hillsRiseFarFromTown() {
    double far = 0;
    for (int i = 0; i < 36; i++) {
      double a = i * Math.PI / 18;
      far = Math.max(far, Landscape.heightAt(2000 * Math.cos(a), 2000 * Math.sin(a)));
    }
    assertTrue(far > 50, "something stands tall 2 km out, got " + far);
  }

  @Test
  public void theWaterIsAFlatSheetAtWaterLevel() {
    MeshBuilder water = Landscape.water(100, 10);
    assertEquals(20 * 6, assertWellFormed(water));
    assertArrayEquals(new double[] {Landscape.WATER_LEVEL, Landscape.WATER_LEVEL},
        range(water, 2), 1e-6);
    assertArrayEquals(new double[] {-100, 100}, range(water, 1), 1e-4);
  }

  @Test
  public void treesStandOnDryGentleGroundOutsideTown() {
    List<Landscape.Tree> trees = Landscape.trees();
    assertFalse(trees.isEmpty());
    assertTrue(trees.stream().anyMatch(Landscape.Tree::conifer));
    assertTrue(trees.stream().anyMatch(t -> !t.conifer()));
    for (Landscape.Tree t : trees) {
      assertTrue(Math.hypot(t.x(), t.y()) >= Landscape.TREE_FREE_RADIUS);
      assertTrue(Landscape.riverDistance(t.x(), t.y()) >= Landscape.RIVER_BANK + 2);
      assertEquals(Landscape.heightAt(t.x(), t.y()), t.z(), EPS);
      assertTrue(t.z() >= 0);
    }
    assertEquals(trees, Landscape.trees(), "the same seed gives the same forest");
  }

  @Test
  public void theForestHasTrunksAndBothKindsOfCrown() {
    Landscape.Forest forest = Landscape.forest();
    assertTrue(assertWellFormed(forest.trunks()) > 0);
    assertTrue(assertWellFormed(forest.broadleaf()) > 0);
    assertTrue(assertWellFormed(forest.conifers()) > 0);
  }

  @Test
  public void smoothstepEasesFromZeroToOne() {
    assertEquals(0, Landscape.smoothstep(1, 3, 0), EPS);
    assertEquals(0.5, Landscape.smoothstep(1, 3, 2), EPS);
    assertEquals(1, Landscape.smoothstep(1, 3, 5), EPS);
  }
}
