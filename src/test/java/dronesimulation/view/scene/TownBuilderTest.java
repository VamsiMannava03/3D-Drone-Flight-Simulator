package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.DemoScenario;
import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.obstacles.BoxObstacle;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.obstacles.SphereObstacle;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link TownBuilder}, and through it the street, house and garden planning of
 * {@link Neighbourhood}, {@link HousePlan} and {@link Yard}.
 */
public class TownBuilderTest {

  private static List<Obstacle> demoTown() {
    return new SimulationEngine(DemoScenario.factory(DemoScenario.DEFAULT_SEED)).snapshot()
        .obstacles();
  }

  @Test
  public void theDemoTownHasRoadsBuildingsRoofsAndGardens() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(demoTown()).meshes();
    for (MeshBuilder mesh : meshes.values()) {
      assertWellFormed(mesh);
    }
    assertTrue(meshes.containsKey(TownBuilder.ROAD), "streets");
    assertTrue(meshes.containsKey(TownBuilder.SIDEWALK), "sidewalks");
    assertTrue(meshes.containsKey(TownBuilder.LANE_LINE), "lane lines");
    boolean roofs = false;
    for (int roof : TownBuilder.HOUSE_ROOFS) {
      roofs |= meshes.containsKey(roof);
    }
    assertTrue(roofs, "house roofs");
    assertTrue(meshes.size() > 10, "many colours, got " + meshes.size());
  }

  @Test
  public void theTownIsTheSameEveryTime() {
    Map<Integer, MeshBuilder> first = TownBuilder.town(demoTown()).meshes();
    Map<Integer, MeshBuilder> second = TownBuilder.town(demoTown()).meshes();
    assertEquals(first.keySet(), second.keySet());
    for (int colour : first.keySet()) {
      assertArrayEquals(first.get(colour).toArray(), second.get(colour).toArray());
    }
  }

  @Test
  public void aPlainBoxIsDrawnAsABlockWithNoStreets() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(List.of(
        new BoxObstacle("crate", new Vector3D(0, 0, 0), new Vector3D(2, 2, 2)))).meshes();
    assertEquals(List.of(TownBuilder.BUILDING_COLOURS[0]), List.copyOf(meshes.keySet()));
    assertEquals(36, meshes.get(TownBuilder.BUILDING_COLOURS[0]).vertexCount());
  }

  @Test
  public void aLoneHouseGetsAStreetAndAGarden() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(List.of(new Building("home",
        new Vector3D(0, 0, 0), new Vector3D(10, 8, 7), Building.Style.HOUSE))).meshes();
    for (MeshBuilder mesh : meshes.values()) {
      assertWellFormed(mesh);
    }
    assertTrue(meshes.size() > 3, "walls, roof, street and garden colours");
  }

  @Test
  public void noObstaclesMeansNoTown() {
    assertTrue(TownBuilder.town(List.of()).meshes().isEmpty());
  }

  @Test
  public void theLandscapeIsColouredByHeightAndPlace() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.landscape().meshes();
    for (MeshBuilder mesh : meshes.values()) {
      assertWellFormed(mesh);
    }
    assertTrue(meshes.containsKey(TownBuilder.FIELD));
    assertTrue(meshes.containsKey(TownBuilder.TRUNK));
    assertEquals(TownBuilder.SAND,
        TownBuilder.groundColour(Landscape.riverCentreX(0), 0, -1));
    assertEquals(TownBuilder.SNOW, TownBuilder.groundColour(2500, 0, 300));
    assertEquals(TownBuilder.ROCK, TownBuilder.groundColour(2500, 0, 150));
    assertEquals(TownBuilder.GRASS, TownBuilder.groundColour(2500, 0, 20));
    assertEquals(TownBuilder.FIELD, TownBuilder.groundColour(0, 0, 0));
  }

  @Test
  public void theWaterRunsTheLengthOfTheTerrain() {
    MeshBuilder water = TownBuilder.water();
    assertWellFormed(water);
    assertArrayEquals(new double[] {-TownBuilder.TERRAIN_HALF_SIZE, TownBuilder.TERRAIN_HALF_SIZE},
        Meshes.range(water, 1), 1e-2);
  }

  @Test
  public void aFootprintScalesAUnitShapeOntoARectangle() {
    float[] at = TownBuilder.footprint(2, 4, 6, 10, 1, 3);
    assertArrayEquals(new double[] {6, 10, 4, 1}, Mat4.transform(at, 0.5, 0.5, 1, 1), 1e-5);
    assertArrayEquals(new double[] {2, 4, 1, 1}, Mat4.transform(at, -0.5, -0.5, 0, 1), 1e-5);
  }

  @Test
  public void towersHaveRowsOfWindowsAndAFewAreLit() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(List.of(
        Building.block("Tower", 0, 0, 10, 10, 28))).meshes();
    assertTrue(meshes.containsKey(TownBuilder.WINDOW), "dark windows");
    assertTrue(meshes.containsKey(TownBuilder.LIT_WINDOW), "lit windows");
    int windows = (meshes.get(TownBuilder.WINDOW).vertexCount()
        + meshes.get(TownBuilder.LIT_WINDOW).vertexCount()) / 36;
    // 8 floors of 3.5 m in 28 m, 3 windows on each of 4 sides
    assertEquals(8 * 4 * 3, windows);
    assertEquals(TownBuilder.lit(3, 2, 1, 0), TownBuilder.lit(3, 2, 1, 0), "the same each time");
  }

  @Test
  public void aRoofIsAStairOfBlocksThatNarrowsToTheRidge() {
    ColourBatch batch = new ColourBatch();
    TownBuilder.steppedRoof(batch, Mat4.identity(), 10, 8, 2.1, false, 0x123456);
    MeshBuilder roof = batch.meshes().get(0x123456);
    assertEquals(3 * 36, roof.vertexCount(), "three steps of 0.7 m");
    assertArrayEquals(new double[] {0, 2.1}, Meshes.range(roof, 2), 1e-5);
    assertArrayEquals(new double[] {-5.3, 5.3}, Meshes.range(roof, 0), 1e-5);

    ColourBatch hip = new ColourBatch();
    TownBuilder.steppedRoof(hip, Mat4.identity(), 10, 8, 2.1, true, 0x123456);
    assertEquals(3 * 36, hip.meshes().get(0x123456).vertexCount());
  }

  @Test
  public void aBallIsBuiltFromCubes() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(List.of(
        new SphereObstacle("ball", new Vector3D(0, 0, 10), 3))).meshes();
    MeshBuilder ball = meshes.get(TownBuilder.BUILDING_COLOURS[0]);
    assertWellFormed(ball);
    assertTrue(ball.vertexCount() / 36 > 20, "many cubes");
    double[] z = Meshes.range(ball, 2);
    assertTrue(z[0] >= 7 - 1e-6 && z[1] <= 13 + 1e-6, "inside the ball: " + z[0] + ".." + z[1]);
  }

  @Test
  public void cloudsFloatHighOverTheLandAndAreTheSameEveryTime() {
    MeshBuilder clouds = TownBuilder.clouds();
    assertWellFormed(clouds);
    assertTrue(Meshes.range(clouds, 2)[0] > 100, "well above the towers");
    assertArrayEquals(clouds.toArray(), TownBuilder.clouds().toArray());
  }

  @Test
  public void aShopHasAStripedAwningASignAndALoadingPad() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(List.of(
        Building.shop("Corner Shop", -70, -8, 12, 8, 5))).meshes();
    for (int colour : new int[] {TownBuilder.SHOP_WALL, TownBuilder.SHOP_TRIM,
        TownBuilder.SHOP_ROOF, TownBuilder.AWNING_RED, TownBuilder.AWNING_WHITE,
        TownBuilder.SHOP_GLASS, TownBuilder.SHOP_SIGN, TownBuilder.LOADING_PAD}) {
      assertTrue(meshes.containsKey(colour), Integer.toHexString(colour));
      assertWellFormed(meshes.get(colour));
    }
    // twelve 1 m stripes, every other one red
    assertEquals(6 * 36, meshes.get(TownBuilder.AWNING_RED).vertexCount());
    assertEquals(6 * 36, meshes.get(TownBuilder.AWNING_WHITE).vertexCount());
  }
}
